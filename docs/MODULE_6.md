# Module 6 – SAF Folder Traversal

## Included
- Recursively enumerates regular file documents beneath a user-selected Storage Access Framework tree URI.
- Uses document IDs and tree-scoped URIs supplied by the document provider.
- Tracks visited document IDs to avoid cycles.
- Applies configurable depth and document-count limits (defaults: depth 32, 20,000 documents).
- Returns the existing SelectedDocument model so Module 5 file scanning can scan each result.

## Usage
The UI should launch ACTION_OPEN_DOCUMENT_TREE, take persistable read permission from the returned URI when the provider supports it, then call SafDocumentTreeWalker.listFiles(contentResolver, treeUri). Pass the returned documents to ScanCoordinator.fileScan.

## Notes
- No broad storage permission is requested.
- SAF providers vary; inaccessible items can still fail when hashed and are reported by ScanCoordinator as NOT_SCANNED.
- The limits prevent unexpectedly large trees from monopolizing memory or scan time.
- This module does not follow symbolic links or traverse outside the selected tree.

## Validation
A unit test verifies the conservative default limits. Android provider integration testing and Gradle execution remain pending.
