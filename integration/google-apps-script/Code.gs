// Secretary v2 connector. Configure script properties before deploying.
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
    if (!e || !e.postData || e.postData.contents.length > 262144) return reply_({ok:false});
    const request = JSON.parse(e.postData.contents);
    const props = PropertiesService.getScriptProperties();
    if (!equalToken_(request.token, props.getProperty('SECRETARY_TOKEN'))) return reply_({ok:false});
    const book = SpreadsheetApp.openById(props.getProperty('SECRETARY_SPREADSHEET_ID'));
    if (request.action === 'memoryPull') return memoryPull_(book);
    const sheet = book.getSheetByName(SHEET_NAME);
    if (!sheet || sheet.getLastRow() < 1 || sheet.getLastRow() > MAX_ROWS) return reply_({ok:false});
    if (request.action === 'listPush') return listPush_(book,request);
    if (request.action === 'push') return push_(sheet,book,request);
    if (request.action !== 'pull') return reply_({ok:false});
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
    return reply_({ok:true,version:2,csv:csv,catalog:readCatalog_(book)});
  } catch (error) { return reply_({ok:false,error:'Unable to read task sheet'}); }
}

const WRITABLE = ['Задача','English / заметки','Статус','Плановая дата','Время','Повтор','Интервал','Дни недели (1–7)','Повтор до','Лимит повторов','Сфера','Приоритет','Оценка, мин','Тип повтора: день месяца','Тип повтора: неделя месяца','Тип повтора: день недели'];
function csv_(rows) { return rows.map(row=>row.map(cell=>'"'+String(cell).replace(/"/g,'""')+'"').join(',')).join('\n'); }
function normalized_(range,headers,tz) {
  const values=range.getValues()[0], displayed=range.getDisplayValues()[0];
  return displayed.map((v,i)=>{
    const x=values[i], h=headers[i];
    if(x instanceof Date && ['Плановая дата','Повтор до'].includes(h))return Utilities.formatDate(x,tz,'yyyy-MM-dd');
    if(x instanceof Date && h==='Время')return Utilities.formatDate(x,tz,'HH:mm');
    if(typeof x==='number' && ['Интервал','Лимит повторов','Приоритет','Оценка, мин','Тип повтора: день месяца','Тип повтора: неделя месяца','Тип повтора: день недели'].includes(h))return String(x);
    return v;
  });
}
function push_(sheet,book,req) {
  const lock=LockService.getScriptLock();
  if(!lock.tryLock(10000))return reply_({ok:false,error:'Busy'});
  try {
    if(typeof req.id!=='string'||! /^[A-Za-z0-9_-]{1,128}$/.test(req.id)||!req.patch||typeof req.patch!=='object')return reply_({ok:false});
    const headers=sheet.getRange(1,1,1,COLUMN_COUNT).getDisplayValues()[0], index=h=>headers.indexOf(h);
    if(index('ID')!==0||WRITABLE.some(h=>index(h)<0)||index('Правило JSON')<0||index('Изменено UTC')<0)return reply_({ok:false});
    const last=sheet.getLastRow();
    const ids=last>1?sheet.getRange(2,1,last-1,1).getDisplayValues().flat():[];
    const matches=ids.map((id,i)=>id===req.id?i+2:-1).filter(i=>i>0);
    if(matches.length>1)return reply_({ok:true,version:2,conflict:true});
    const exists=matches.length===1;
    const row=exists?matches[0]:last+1;
    const tz=book.getSpreadsheetTimeZone();
    if(exists!==(req.expected!==null))return reply_({ok:true,version:2,conflict:true});
    if(!exists&&row>MAX_ROWS)return reply_({ok:false});
    if(!exists&&row>sheet.getMaxRows())sheet.insertRowsAfter(sheet.getMaxRows(),1);
    const range=sheet.getRange(row,1,1,COLUMN_COUNT);
    const before=normalized_(range,headers,tz);
    if(exists&&headers.some((h,i)=>String(req.expected[h]??'')!==before[i]))return reply_({ok:true,version:2,conflict:true});
    const allowed=exists?WRITABLE:WRITABLE.concat(['Список','ID списка (источник)']);
    if(Object.keys(req.patch).some(h=>!allowed.includes(h)||typeof req.patch[h]!=='string'||req.patch[h].length>10000))return reply_({ok:false});
    if('Статус' in req.patch&&!['Открыто','Выполнено','Удалено'].includes(req.patch['Статус']))return reply_({ok:false});
    const raw=range.getValues()[0], formulas=range.getFormulas()[0];
    const literal=s=>typeof s==='string'&&s.startsWith('=')?"'"+s:s;
    const next=raw.map((v,i)=>formulas[i]||literal(v));
    if(!exists)next[0]=req.id;
    for(const [h,value] of Object.entries(req.patch)){
      let v=literal(value);
      if(['Плановая дата','Повтор до'].includes(h)&&value){
        if(!/^\d{4}-\d{2}-\d{2}$/.test(value))return reply_({ok:false});
        const d=new Date(value+'T00:00:00Z');if(isNaN(d.getTime()))return reply_({ok:false});
        v=(d.getTime()-Date.UTC(1899,11,30))/86400000;
      }else if(['Интервал','Лимит повторов','Приоритет','Оценка, мин','Тип повтора: день месяца','Тип повтора: неделя месяца','Тип повтора: день недели'].includes(h)&&value){
        if(!/^-?\d+$/.test(value))return reply_({ok:false});v=Number(value);
      }
      next[index(h)]=v;
    }
    if(req.history!==null||typeof req.reminder==="boolean"){
      if(req.history!==null&&(!req.history||['completed','skipped'].some(k=>!Array.isArray(req.history[k])||req.history[k].length>10000||req.history[k].some(d=>typeof d!=='string'||!/^\d{4}-\d{2}-\d{2}$/.test(d)))))return reply_({ok:false});
      let rule={};
      const current=raw[index('Правило JSON')];
      if(current){try{rule=JSON.parse(current)}catch(e){return reply_({ok:true,version:2,conflict:true})}}
      if(!rule||typeof rule!=='object'||Array.isArray(rule))return reply_({ok:true,version:2,conflict:true});
      if(req.history!==null)rule.secretaryHistory={completed:req.history.completed,skipped:req.history.skipped};
      if(typeof req.reminder==="boolean")rule.secretaryReminder=req.reminder;
      next[index('Правило JSON')]=JSON.stringify(rule);
    }
    next[index('Изменено UTC')]=new Date().toISOString();
    if(!exists&&!String(next[index('Задача')]).trim())return reply_({ok:false});
    // One row write; preserve unrelated cells, formulas, formatting and validation.
    range.setValues([next]);
    for(const h of ['Плановая дата','Повтор до'])if(req.patch[h])sheet.getRange(row,index(h)+1).setNumberFormat('yyyy-mm-dd');
    SpreadsheetApp.flush();
    return reply_({ok:true,version:2,csv:csv_([headers,normalized_(range,headers,tz)])});
  } finally {lock.releaseLock();}
}

/* List metadata has its own tab; original task rows and source list IDs are never rewritten. */
const CATALOG_SHEET = 'Secretary List Catalog';
const CATALOG_HEADERS = ['ID','Source name','Display name','Deleted'];
function catalogRows_(book){
  const sheet=book.getSheetByName(CATALOG_SHEET);
  if(!sheet)return {sheet:null,records:[]};
  const header=sheet.getRange(1,1,1,4).getDisplayValues()[0];
  if(JSON.stringify(header)!==JSON.stringify(CATALOG_HEADERS))throw new Error('Invalid catalog schema');
  const count=sheet.getLastRow()-1;
  if(count>20000)throw new Error('Catalog too large');
  const rows=count>0?sheet.getRange(2,1,count,4).getValues():[];
  const seen=new Set(),records=[];
  rows.forEach((v,i)=>{
    if(!v[0])return;
    if(seen.has(String(v[0])))throw new Error('Duplicate catalog ID');
    seen.add(String(v[0]));
    records.push({row:i+2,record:{id:String(v[0]),sourceName:String(v[1]),name:String(v[2]),deleted:v[3]===true||String(v[3]).toLowerCase()==='true'}});
  });
  return {sheet,records};
}
function readCatalog_(book){return catalogRows_(book).records.map(r=>r.record);}
function listPush_(book,request){
  const lock=LockService.getScriptLock();
  if(!lock.tryLock(10000))return reply_({ok:false,error:'Busy'});
  try{
    const r=request.record;
    if(!r||typeof r.id!=='string'||r.id.length<1||r.id.length>200||typeof r.sourceName!=='string'||r.sourceName.length<1||r.sourceName.length>100||['タスク','宿題'].includes(r.sourceName)||typeof r.name!=='string'||r.name.length>100||typeof r.deleted!=='boolean'||[r.id,r.sourceName,r.name].some(s=>/[\u0000-\u001f]/.test(s))||['~default','uyby0w1GhcfIAz_2'].includes(r.id))return reply_({ok:false});
    const data=catalogRows_(book);
    const existing=data.records.find(x=>x.record.id===r.id);
    const old=existing?existing.record:null;
    const eq=(a,b)=>a===null&&b===null||!!a&&!!b&&a.id===b.id&&a.sourceName===b.sourceName&&a.name===b.name&&a.deleted===b.deleted;
    if(eq(old,r))return reply_({ok:true,version:2,record:old});
    if(!eq(old,request.expected))return reply_({ok:true,version:2,conflict:true,record:old});
    if(old&&old.sourceName!==r.sourceName)return reply_({ok:false});
    let sheet=data.sheet;
    if(!sheet){sheet=book.insertSheet(CATALOG_SHEET);sheet.getRange(1,1,1,4).setValues([CATALOG_HEADERS]);sheet.setFrozenRows(1);}
    const row=existing?existing.row:sheet.getLastRow()+1;
    if(row>20001)return reply_({ok:false});
    if(row>sheet.getMaxRows())sheet.insertRowsAfter(sheet.getMaxRows(),1);
    const literal=s=>s.startsWith('=')?"'"+s:s;
    sheet.getRange(row,1,1,3).setNumberFormat('@');
    sheet.getRange(row,1,1,4).setValues([[literal(r.id),literal(r.sourceName),literal(r.name),r.deleted]]);
    SpreadsheetApp.flush();
    return reply_({ok:true,version:2,record:r});
  }finally{lock.releaseLock();}
}


// Read only explicitly enabled memory records. Never include memory in routine task pulls.
function memoryPull_(book) {
  const sheet = book.getSheetByName('Secretary Memory');
  if (!sheet) return reply_({ok:true,version:2,memory:[]});
  const last = sheet.getLastRow();
  if(last<1 || last>1000) return reply_({ok:false,error:'Invalid memory sheet size'});
  const data=sheet.getRange(1,1,last,5).getValues();
  const expected=['Category','Topic','Memory','Share with Secretary AI','Updated'];
  if(JSON.stringify(data[0])!==JSON.stringify(expected)) return reply_({ok:false,error:'Invalid memory headers'});
  const rows=[];
  let size=0;
  for(const row of data.slice(1)){
    if(row[3]!==true || !String(row[2]).trim()) continue;
    const category=String(row[0]),topic=String(row[1]),value=String(row[2]);
    if(category.length>80||topic.length>200||value.length>4000) return reply_({ok:false,error:'Memory record too large'});
    size+=category.length+topic.length+value.length;
    if(rows.length>=200||size>60000) return reply_({ok:false,error:'Enabled memory exceeds the context limit'});
    rows.push({category:category,topic:topic,value:value});
  }
  return reply_({ok:true,version:2,memory:rows});
}
