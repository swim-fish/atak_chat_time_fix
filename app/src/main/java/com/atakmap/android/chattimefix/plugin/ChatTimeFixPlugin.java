package com.atakmap.android.chattimefix.plugin;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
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
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatTimeFixPlugin implements IPlugin {

    private static final String TAG = "ChatTimeFix";

    private final Context pluginContext;
    private final IHostUIService uiService;
    private final ToolbarItem toolbarItem;
    /** Tool icon: layer 0 is the white icon ATAK tints, layer 1 the yellow wrench. */
    private final LayerDrawable toolIcon;
    private final Drawable alertLayer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);

    private Pane pane;
    private View root;
    private TextView status;
    private CheckBox selectAll;
    private LinearLayout rows;
    private Button removeSelected;
    private Button findButton;

    /** Findings shown in the list, in the same order as {@link #boxes}. */
    private final List<FutureMessageScanner.Finding> shown = new ArrayList<>();
    private final List<CheckBox> boxes = new ArrayList<>();
    private boolean syncingSelectAll;

    public ChatTimeFixPlugin(IServiceController serviceController) {
        PluginContextProvider ctxProvider = serviceController.getService(PluginContextProvider.class);
        pluginContext = ctxProvider.getPluginContext();
        pluginContext.setTheme(R.style.ATAKPluginTheme);
        uiService = serviceController.getService(IHostUIService.class);

        // ATAK tints only layer 0 of a LayerDrawable, so layer 1 keeps its yellow. Its alpha
        // switches the wrench between yellow (future messages exist) and the plain menu color.
        toolIcon = (LayerDrawable) pluginContext.getResources().getDrawable(R.drawable.ic_tool).mutate();
        alertLayer = toolIcon.getDrawable(1);
        alertLayer.setAlpha(0);

        toolbarItem = new ToolbarItem.Builder(
                        pluginContext.getString(R.string.app_name),
                        MarshalManager.marshal(
                                toolIcon,
                                android.graphics.drawable.Drawable.class,
                                gov.tak.api.commons.graphics.Drawable.class))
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
        // ChatDatabase's change listener is not public, so the icon is checked once at start
        // and again after every scan or removal in the pane.
        checkIcon();
    }

    @Override
    public void onStop() {
        if (uiService != null) {
            uiService.removeToolbarItem(toolbarItem);
        }
    }

    /** Checks for future messages in the background and updates the icon. */
    private void checkIcon() {
        runInBackground(() -> {
            boolean future;
            try {
                future = scanner().hasAny(System.currentTimeMillis(), ChatTime.DEFAULT_TOLERANCE_MS);
            } catch (RuntimeException e) {
                Log.e(TAG, "icon check failed", e);
                future = false;
            }
            final boolean alert = future;
            mainHandler.post(() -> setAlert(alert));
        });
    }

    private void setAlert(boolean alert) {
        int alpha = alert ? 255 : 0;
        if (alertLayer.getAlpha() != alpha) {
            alertLayer.setAlpha(alpha);
            toolIcon.invalidateSelf();
            Log.d(TAG, "tool icon " + (alert ? "yellow: future messages" : "white"));
        }
    }

    private void showPane() {
        if (pane == null) {
            root = PluginLayoutInflater.inflate(pluginContext, R.layout.main_layout, null);
            status = root.findViewById(R.id.status);
            selectAll = root.findViewById(R.id.select_all);
            rows = root.findViewById(R.id.rows);
            removeSelected = root.findViewById(R.id.remove_selected);
            findButton = root.findViewById(R.id.find);
            findButton.setOnClickListener(v -> find());
            selectAll.setOnCheckedChangeListener((b, checked) -> {
                if (syncingSelectAll) {
                    return;
                }
                for (CheckBox box : boxes) {
                    box.setChecked(checked);
                }
                updateSelection();
            });
            removeSelected.setOnClickListener(v -> confirmRemove(selected()));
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

    private void find() {
        runInBackground(() -> {
            List<FutureMessageScanner.Finding> found =
                    scanner().scan(System.currentTimeMillis(), ChatTime.DEFAULT_TOLERANCE_MS);
            Log.d(TAG, "scan found " + found.size() + " future message(s)");
            root.post(() -> {
                setAlert(!found.isEmpty());
                showList(found);
                status.setText(found.isEmpty()
                        ? pluginContext.getString(R.string.status_none)
                        : pluginContext.getString(R.string.status_found, found.size()));
            });
        });
    }

    /** Rebuilds the selectable list; nothing is checked until the user picks. */
    private void showList(List<FutureMessageScanner.Finding> found) {
        shown.clear();
        boxes.clear();
        rows.removeAllViews();
        for (FutureMessageScanner.Finding f : found) {
            LinearLayout row = new LinearLayout(pluginContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int pad = (int) (4 * pluginContext.getResources().getDisplayMetrics().density);
            row.setPadding(0, pad, 0, pad);

            CheckBox box = new CheckBox(pluginContext);
            box.setOnCheckedChangeListener((b, checked) -> updateSelection());
            row.addView(box, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));

            TextView text = new TextView(pluginContext);
            text.setText(describe(f));
            text.setTextColor(0xffffffff);
            text.setOnClickListener(v -> box.toggle());
            row.addView(text, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            Button remove = new Button(pluginContext);
            remove.setText(pluginContext.getString(R.string.remove));
            remove.setOnClickListener(v -> confirmRemove(Collections.singletonList(f)));
            row.addView(remove, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));

            rows.addView(row);
            shown.add(f);
            boxes.add(box);
        }
        int visibility = found.isEmpty() ? View.GONE : View.VISIBLE;
        selectAll.setVisibility(visibility);
        removeSelected.setVisibility(visibility);
        updateSelection();
    }

    private List<FutureMessageScanner.Finding> selected() {
        List<FutureMessageScanner.Finding> out = new ArrayList<>();
        for (int i = 0; i < boxes.size(); i++) {
            if (boxes.get(i).isChecked()) {
                out.add(shown.get(i));
            }
        }
        return out;
    }

    private void updateSelection() {
        int count = selected().size();
        removeSelected.setEnabled(count > 0);
        removeSelected.setText(pluginContext.getString(R.string.remove_selected, count));
        syncingSelectAll = true;
        selectAll.setChecked(!boxes.isEmpty() && count == boxes.size());
        syncingSelectAll = false;
    }

    private String describe(FutureMessageScanner.Finding f) {
        return fmt.format(new Date(f.effectiveTime))
                + "  [" + f.conversationName + "]\n"
                + f.senderCallsign + ": " + f.message;
    }

    /** Shows the messages that will be removed and removes them only on OK. */
    private void confirmRemove(List<FutureMessageScanner.Finding> targets) {
        if (targets.isEmpty()) {
            return;
        }
        StringBuilder list = new StringBuilder();
        for (FutureMessageScanner.Finding f : targets) {
            list.append("• ").append(describe(f)).append("\n\n");
        }
        list.append(pluginContext.getString(R.string.confirm_footer));
        final List<FutureMessageScanner.Finding> copy = new ArrayList<>(targets);
        new AlertDialog.Builder(MapView.getMapView().getContext())
                .setTitle(pluginContext.getString(R.string.confirm_title, copy.size()))
                .setMessage(list.toString())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> runInBackground(() -> {
                    int removed = scanner().remove(copy);
                    Log.d(TAG, "removed " + removed + " of " + copy.size());
                    List<FutureMessageScanner.Finding> left =
                            scanner().scan(System.currentTimeMillis(), ChatTime.DEFAULT_TOLERANCE_MS);
                    root.post(() -> {
                        setAlert(!left.isEmpty());
                        showList(left);
                        // After a removal the same button scans again, e.g. for new messages.
                        findButton.setText(pluginContext.getString(R.string.rescan));
                        status.setText(pluginContext.getString(
                                R.string.status_removed, removed, copy.size()));
                    });
                }))
                .show();
    }

    private static void runInBackground(Runnable r) {
        Thread t = new Thread(r, TAG);
        t.setDaemon(true);
        t.start();
    }
}
