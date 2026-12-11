# Connect Secretary to Google Sheets

Secretary works offline. To use an existing Secretary task sheet, deploy the supplied v2 connector. It supports reading tasks, pushing edits, managing list metadata and reading explicitly shared memory. The **Two-way sync** switch on the phone controls whether the phone pushes changes. Anyone holding both the deployment URL and token can call the connector's write operations.

## Set up the connector

1. Create a standalone [Apps Script project](https://script.google.com/home). Copy in `Code.gs`, enable the manifest in Project Settings, and copy in `appsscript.json`.
2. Add the script properties `SECRETARY_SPREADSHEET_ID` (your private spreadsheet ID) and `SECRETARY_TOKEN` (a random 32–128 character password using letters, digits, underscores or hyphens).
3. Deploy as a **Web app**, executing as **Me** with **Anyone** access. Authorize the spreadsheet scope. The script checks the token before opening the spreadsheet. Keep the token private and the spreadsheet sharing settings restricted. An administrator can disable this deployment option.
4. In Secretary's Google Sheets connection settings, enter the deployment URL ending in `/exec` and the token. Save and refresh. Check the imported tasks and the invalid-row count before enabling two-way sync.
5. To update an existing deployment, replace the source, save, then choose **Manage deployments → Edit → New version → Deploy**. The deployment retains its URL and token. Reauthorize if the manifest's scope has changed.

## Daily use

- A pull reads columns A–AD of **База задач** and the optional **Secretary List Catalog**. It keeps pending phone edits. A task missing from a pull is preserved locally. An explicit deletion has status **Удалено**.
- Edits made while the phone is connected to a configured sheet enter a persistent queue, including edits made without internet access. Existing local-only tasks are not bulk-uploaded on first connection. Two-way sync uploads queued edits and checks the previous row before writing. Review conflicts in the app. A physically missing row may require inspection in the sheet.
- The foreground auto-refresh setting and Android background sync are separate options. Background sync uses Android WorkManager, requires network access, and can be delayed by power settings.
- Recurring tasks keep individual completed and skipped dates in `secretaryHistory` inside **Правило JSON**. The Android app reads this history. Other clients need to read the same field to show per-occurrence completion.
- The first list metadata write creates **Secretary List Catalog**, with ID, Source name, Display name and Deleted columns. Renaming a reference list updates its display metadata.
- The optional `memoryPull` action reads only rows with a checked box in column D of **Secretary Memory**. The headers are **Category**, **Topic**, **Memory**, **Share with Secretary AI**, and **Updated**. Task refreshes never request this sheet.

The script lock serializes connector writes. Direct edits in Sheets can still race with a connector write. If the token is exposed, rotate it in the script properties and update the phone or disable the deployment.
