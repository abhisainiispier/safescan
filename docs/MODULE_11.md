# Module 11 – Threat response actions

## Delivered
- Added `ThreatActionHandler` for user-initiated response actions.
- App uninstall requests are routed to Android's `ACTION_DELETE` system UI. SafeScan cannot silently uninstall another app, and the user must complete the system confirmation.
- Selected-file deletion is routed through the Storage Access Framework document provider using `DocumentsContract.deleteDocument`.
- Both methods validate their inputs and do not run automatically during scanning.

## Required UI flow
Before invoking either method, the app must show a clear confirmation dialog naming the app or file and explaining the consequence. Only a confirmed malicious finding should expose these actions. Record `UNINSTALL_REQUESTED` as a request, not as proof the app was removed; record file deletion only when the document provider returns success. Providers may reject deletion or report that it is unsupported.

## Validation
The handler is committed. Android build and device tests have not been run. The confirmation dialog and History screen action buttons remain to be connected in a follow-up UI integration commit.
