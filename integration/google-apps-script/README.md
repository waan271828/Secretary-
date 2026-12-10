# Secretary Google Sheets connector (read-only)

1. Create a standalone Apps Script project at https://script.google.com/home.
2. Copy Code.gs into the editor. In Project Settings enable showing appsscript.json and copy the supplied manifest. The built-in SpreadsheetApp.openById method requires the full spreadsheets OAuth scope; the connector itself implements read operations only.
3. In Project Settings > Script properties add SECRETARY_SPREADSHEET_ID (the private spreadsheet ID) and SECRETARY_TOKEN (a unique random token with at least 32 characters, A-Z, a-z, digits, underscore or hyphen; use a password manager).
4. Deploy > New deployment > Web app. Execute as Me; access Anyone (including anonymous). Authorize Google Sheets access. The endpoint requires the private token in the HTTPS POST body before accessing data; the spreadsheet itself stays private. Do not share the token, store it in source code, or paste it into URLs.
5. Copy the deployment URL ending /exec. In Secretary > Settings > Google Sheets connection, paste the URL and token, optionally enable Refresh on app launch, and tap Save & refresh.

The connector reads A:AD of the task database sheet only. Refresh never writes to the spreadsheet, never removes missing remote rows, and preserves local edits and deletions. The app encrypts the token using Android Keystore and allows only Google HTTPS endpoints. Disable or archive the deployment and rotate the token if compromised. If anonymous web app deployments are disabled by your Google administrator, this method is unavailable.

If upgrading from the initial manifest, save it and update the existing web app deployment to a new version, then authorize the changed scope. The existing /exec URL remains the same.
