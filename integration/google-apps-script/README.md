# Secretary Google Sheets connector (read-only)

1. Create a standalone Apps Script project at https://script.google.com/home.
2. Copy Code.gs into the editor. In Project Settings enable showing appsscript.json and copy the supplied manifest. The built-in SpreadsheetApp.openById method requires the full spreadsheets OAuth scope; the connector itself implements read operations only.
3. In Project Settings > Script properties add SECRETARY_SPREADSHEET_ID (the private spreadsheet ID) and SECRETARY_TOKEN (a unique random token with at least 32 characters, A-Z, a-z, digits, underscore or hyphen; use a password manager).
4. Deploy > New deployment > Web app. Execute as Me; access Anyone (including anonymous). Authorize Google Sheets access. The endpoint requires the private token in the HTTPS POST body before accessing data; the spreadsheet itself stays private. Do not share the token, store it in source code, or paste it into URLs.
5. Copy the deployment URL ending /exec. In Secretary > Settings > Google Sheets connection, paste the URL and token, optionally enable Refresh on app launch, and tap Save & refresh.

The connector reads A:AD of the task database sheet only. Refresh never writes to the spreadsheet, never removes missing remote rows, and preserves local edits and deletions. The app encrypts the token using Android Keystore and allows only Google HTTPS endpoints. Disable or archive the deployment and rotate the token if compromised. If anonymous web app deployments are disabled by your Google administrator, this method is unavailable.

If upgrading from the initial manifest, save it and update the existing web app deployment to a new version, then authorize the changed scope. The existing /exec URL remains the same.

## Upgrade to v2
Replace Code.gs in the existing project, save, then Manage deployments > Edit > New version > Deploy. Keep the existing URL and token. Enable Two-way sync explicitly in Android settings. Only task edits made after installing v0.7 and while configured enter the durable queue; existing local-only changes are not uploaded automatically. A conflicting row stays queued rather than being overwritten. Use Settings > Review conflicts to choose a version; if the remote row is missing rather than explicitly deleted, the app leaves it pending for inspection. Deletions are soft (status Deleted). Recurring occurrence history is stored under secretaryHistory in the existing rule JSON. External clients must read this field to interpret non-anchor completion dates. ScriptLock serializes script writes, but other clients editing Sheets directly do not share that lock; simultaneous external writes can still race. No background service: retries run while the app is open.

### List catalog extension (v0.10)
Replace Code.gs and deploy a new version of the existing deployment. No change to token, URL, or manifest. The connector creates Secretary List Catalog on the first list metadata write, with ID, Source name, Display name and Deleted columns. The original task rows are not renamed or deleted when collection metadata changes. Old Android clients ignore the optional catalog data. List writes compare the expected previous record; conflicting writes are rejected for user review.

### Shared memory (v0.17.1)
Deploy a new version of Code.gs on the existing deployment. The optional authenticated memoryPull action reads only rows with TRUE in column D of Secretary Memory. Exact header: Category, Topic, Memory, Share with Secretary AI, Updated. It returns a bounded read-only snapshot; task pulls never include the profile. No token or URL change. Keep the spreadsheet private.
