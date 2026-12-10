// Secretary read-only connector. Configure script properties before deploying.
const SHEET_NAME = 'База задач';
const COLUMN_COUNT = 30;
const MAX_ROWS = 20000;
function reply_(payload) {
  return ContentService.createTextOutput(JSON.stringify(payload)).setMimeType(ContentService.MimeType.JSON);
}
function equalToken_(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || a.length !== b.length || b.length < 32) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}
function doGet() { return reply_({ok:false, error:'POST required'}); }
function doPost(e) {
  try {
    if (!e || !e.postData || e.postData.contents.length > 4096) return reply_({ok:false});
    const request = JSON.parse(e.postData.contents);
    const props = PropertiesService.getScriptProperties();
    if (request.action !== 'pull' || !equalToken_(request.token, props.getProperty('SECRETARY_TOKEN'))) return reply_({ok:false});
    const book = SpreadsheetApp.openById(props.getProperty('SECRETARY_SPREADSHEET_ID'));
    const sheet = book.getSheetByName(SHEET_NAME);
    if (!sheet || sheet.getLastRow() < 1 || sheet.getLastRow() > MAX_ROWS) return reply_({ok:false});
    const range = sheet.getRange(1,1,sheet.getLastRow(),COLUMN_COUNT);
    const displayed = range.getDisplayValues();
    const raw = range.getValues();
    const headers = displayed[0];
    const tz = book.getSpreadsheetTimeZone();
    const dateCols = ['Плановая дата','Повтор до'];
    const numericCols = ['Интервал','Лимит повторов','Приоритет','Оценка, мин','Тип повтора: день месяца','Тип повтора: неделя месяца','Тип повтора: день недели'];
    for (let i = 1; i < displayed.length; i++) {
      for (let j = 0; j < COLUMN_COUNT; j++) {
        const value = raw[i][j], header = headers[j];
        if (value instanceof Date && dateCols.indexOf(header) !== -1) displayed[i][j] = Utilities.formatDate(value,tz,'yyyy-MM-dd');
        else if (value instanceof Date && header === 'Время') displayed[i][j] = Utilities.formatDate(value,tz,'HH:mm');
        else if (typeof value === 'number' && numericCols.indexOf(header) !== -1) displayed[i][j] = String(value);
      }
    }
    const csv = displayed.map(row => row.map(cell => '"' + cell.replace(/"/g,'""') + '"').join(',')).join('\n');
    return reply_({ok:true,version:1,csv:csv});
  } catch (error) { return reply_({ok:false,error:'Unable to read task sheet'}); }
}
