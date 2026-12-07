# Changelog

## 1.0.0 - unreleased

First release.

- Finds chat messages whose sort time (`receiveTime`, or `sentTime` when
  `receiveTime` is missing) is more than 5 minutes in the future.
- Lists them with check boxes and **Select all**; each row has its own
  **Remove** button. A confirmation lists the messages before removal.
- After a removal the scan button reads **Rescan**.
- The tool menu icon shows a yellow wrench while future messages exist. It is
  checked at start and after every scan or removal.
- Declares ATAK 5.6.0 and later.
