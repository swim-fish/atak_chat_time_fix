package com.atakmap.android.chattimefix.plugin;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.atak.plugins.impl.PluginContextProvider;
import com.atak.plugins.impl.PluginLayoutInflater;
import com.atakmap.android.chat.ChatDatabase;
import com.atakmap.android.maps.MapView;
import com.atakmap.coremap.log.Log;

import gov.tak.api.plugin.IPlugin;
import gov.tak.api.plugin.IServiceController;
import gov.tak.api.ui.IHostUIService;
import gov.tak.api.ui.Pane;
import gov.tak.api.ui.PaneBuilder;
import gov.tak.api.ui.ToolbarItem;
import gov.tak.api.ui.ToolbarItemAdapter;
import gov.tak.platform.marshal.MarshalManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class ChatTimeFixPlugin implements IPlugin {

    private static final String TAG = "ChatTimeFix";
    private static final String ALL_CHAT_ROOMS = "All Chat Rooms";

    private final Context pluginContext;
    private final IHostUIService uiService;
    private final ToolbarItem toolbarItem;
    private Pane pane;
    private View root;
    private TextView status;
    private TextView results;
    private Button delete;
    private List<FutureMessageScanner.Finding> lastFindings = new ArrayList<>();

    public ChatTimeFixPlugin(IServiceController serviceController) {
        PluginContextProvider ctxProvider = serviceController.getService(PluginContextProvider.class);
        pluginContext = ctxProvider.getPluginContext();
        pluginContext.setTheme(R.style.ATAKPluginTheme);
        uiService = serviceController.getService(IHostUIService.class);

        toolbarItem = new ToolbarItem.Builder(
                        pluginContext.getString(R.string.app_name),
                        MarshalManager.marshal(
                                pluginContext.getResources().getDrawable(R.drawable.ic_launcher),
                                android.graphics.drawable.Drawable.class,
                                gov.tak.api.commons.graphics.Bitmap.class))
                .setListener(new ToolbarItemAdapter() {
                    @Override
                    public void onClick(ToolbarItem item) {
                        showPane();
                    }
                })
                .setIdentifier(pluginContext.getPackageName())
                .build();
    }

    @Override
    public void onStart() {
        if (uiService != null) {
            uiService.addToolbarItem(toolbarItem);
        }
    }

    @Override
    public void onStop() {
        if (uiService != null) {
            uiService.removeToolbarItem(toolbarItem);
        }
    }

    private void showPane() {
        if (pane == null) {
            root = PluginLayoutInflater.inflate(pluginContext, R.layout.main_layout, null);
            status = root.findViewById(R.id.status);
            results = root.findViewById(R.id.results);
            delete = root.findViewById(R.id.delete);
            root.findViewById(R.id.scan).setOnClickListener(v -> scan());
            delete.setOnClickListener(v -> confirmDelete());
            root.findViewById(R.id.add_test).setOnClickListener(v -> addTestMessage());
            pane = new PaneBuilder(root)
                    .setMetaValue(Pane.RELATIVE_LOCATION, Pane.Location.Default)
                    .setMetaValue(Pane.PREFERRED_WIDTH_RATIO, 0.5D)
                    .setMetaValue(Pane.PREFERRED_HEIGHT_RATIO, 0.5D)
                    .build();
        }
        if (!uiService.isPaneVisible(pane)) {
            uiService.showPane(pane, null);
        }
    }

    private FutureMessageScanner scanner() {
        return new FutureMessageScanner(ChatDatabase.getInstance(pluginContext));
    }

    private void scan() {
        runInBackground(() -> {
            List<FutureMessageScanner.Finding> found =
                    scanner().scan(System.currentTimeMillis(), ChatTime.DEFAULT_TOLERANCE_MS);
            Log.d(TAG, "scan found " + found.size() + " future message(s)");
            root.post(() -> show(found));
        });
    }

    private void show(List<FutureMessageScanner.Finding> found) {
        lastFindings = found;
        delete.setEnabled(!found.isEmpty());
        status.setText(found.isEmpty()
                ? pluginContext.getString(R.string.status_none)
                : pluginContext.getString(R.string.status_found, found.size()));
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        StringBuilder sb = new StringBuilder();
        for (FutureMessageScanner.Finding f : found) {
            sb.append(fmt.format(new Date(f.effectiveTime)))
                    .append(f.receiveTime != null ? " (receive)" : " (sent)")
                    .append("  [").append(f.conversationName).append("]  ")
                    .append(f.senderCallsign).append(": ")
                    .append(f.message)
                    .append('\n');
        }
        results.setText(sb.toString());
    }

    private void confirmDelete() {
        final List<FutureMessageScanner.Finding> targets = new ArrayList<>(lastFindings);
        if (targets.isEmpty()) {
            return;
        }
        new AlertDialog.Builder(MapView.getMapView().getContext())
                .setTitle(pluginContext.getString(R.string.confirm_title, targets.size()))
                .setMessage(pluginContext.getString(R.string.confirm_body))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> runInBackground(() -> {
                    int removed = scanner().remove(targets);
                    Log.d(TAG, "removed " + removed + " of " + targets.size());
                    List<FutureMessageScanner.Finding> left =
                            scanner().scan(System.currentTimeMillis(), ChatTime.DEFAULT_TOLERANCE_MS);
                    root.post(() -> {
                        show(left);
                        status.setText(pluginContext.getString(
                                R.string.status_removed, removed, targets.size()));
                    });
                }))
                .show();
    }

    private void addTestMessage() {
        runInBackground(() -> {
            long future = System.currentTimeMillis() + 24L * 60 * 60 * 1000;
            Bundle b = new Bundle();
            b.putString("conversationName", ALL_CHAT_ROOMS);
            b.putString("conversationId", ALL_CHAT_ROOMS);
            b.putString("messageId", UUID.randomUUID().toString());
            b.putString("senderUid", "lab-chattimefix-test");
            b.putString("senderCallsign", "TIME-FIX-TEST");
            b.putString("parent", "RootContactGroup");
            b.putString("message", "future test message (+1 day)");
            b.putLong("sentTime", future);
            b.putLong("receiveTime", future);
            boolean ok;
            try {
                ok = !ChatDatabase.getInstance(pluginContext).addChat(b).isEmpty();
            } catch (RuntimeException e) {
                Log.e(TAG, "addChat failed", e);
                ok = false;
            }
            final boolean added = ok;
            root.post(() -> status.setText(pluginContext.getString(
                    added ? R.string.status_test_added : R.string.status_test_failed)));
        });
    }

    private static void runInBackground(Runnable r) {
        Thread t = new Thread(r, TAG);
        t.setDaemon(true);
        t.start();
    }
}
