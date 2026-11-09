'use strict';
const {app,BrowserWindow,dialog}=require('electron');
const {spawn}=require('node:child_process');
const fs=require('node:fs'),path=require('node:path'),http=require('node:http'),net=require('node:net'),crypto=require('node:crypto');
const URL='http://127.0.0.1:19095';
let server=null,window=null,quitting=false;
const secret=crypto.randomBytes(32).toString('hex');
const single=app.requestSingleInstanceLock();
if(!single)app.quit();
else app.on('second-instance',()=>{if(window){if(window.isMinimized())window.restore();window.focus();}});
function available(){
 return new Promise(resolve=>{
  const s=net.connect({host:'127.0.0.1',port:19095});
  s.once('connect',()=>{s.destroy();resolve(false)});
  s.once('error',()=>resolve(true));
  s.setTimeout(2500,()=>{s.destroy();resolve(false)});
 });
}
function healthy(){
 return new Promise(resolve=>{
  const r=http.get(URL+'/',res=>{res.resume();resolve(res.statusCode===200)});
  r.setTimeout(2000,()=>r.destroy());r.once('error',()=>resolve(false));
 });
}
const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));
async function start(){
 const dataDir=path.join(app.getPath('userData'),'data');fs.mkdirSync(dataDir,{recursive:true});
 if(!await available())throw new Error('Port 19095 is occupied. Close other copies and retry.');
 const resources=app.isPackaged?process.resourcesPath:path.join(__dirname,'resources');
 const java=path.join(resources,'runtime','bin','java.exe'),jar=path.join(resources,'backend','app.jar');
 if(!fs.existsSync(java)||!fs.existsSync(jar))throw new Error('Bundled Java runtime or backend is missing.');
 const logfile=path.join(dataDir,'backend.log'),log=fs.createWriteStream(logfile,{flags:'a'});
 server=spawn(java,['-Dfile.encoding=UTF-8','-jar',jar,'--spring.profiles.active=desktop'],{
  cwd:dataDir,windowsHide:true,env:{...process.env,LRT_DATA_DIR:dataDir,LRT_DESKTOP_TOKEN:secret},
  stdio:['ignore','pipe','pipe']});
 server.stdout.pipe(log,{end:false});server.stderr.pipe(log,{end:false});
 let exited=false;server.once('exit',()=>exited=true);
 for(let i=0;i<150;i++){if(exited)throw new Error('Backend stopped. See '+logfile);
  if(await healthy())return;await sleep(400);}
 throw new Error('Backend startup timed out. See '+logfile);
}
function stopBackend(){
 return new Promise(resolve=>{
  if(!server)return resolve();
  const req=http.request(URL+'/desktop/shutdown',{method:'POST',headers:{'X-Desktop-Token':secret},timeout:2500},res=>{res.resume();res.on('end',resolve)});
  req.on('error',resolve);req.on('timeout',()=>{req.destroy();resolve()});req.end();
 });
}
app.on('before-quit',event=>{
 if(server&&!quitting){event.preventDefault();quitting=true;Promise.race([stopBackend(),sleep(3000)])
  .finally(()=>{try{server.kill()}catch{}server=null;app.quit()});}
});
app.whenReady().then(async()=>{
 if(!single)return;
 window=new BrowserWindow({width:1280,height:840,minWidth:850,minHeight:600,
  title:'LRT Community Hub',autoHideMenuBar:true,backgroundColor:'#f6f9fd',
  webPreferences:{nodeIntegration:false,contextIsolation:true,sandbox:true}});
 window.on('closed',()=>{window=null;app.quit()});
 window.loadURL('data:text/html;charset=utf-8,'+encodeURIComponent('<html><body style="font:20px Segoe UI,sans-serif;text-align:center;padding-top:20vh">Starting LRT Community Hub...</body></html>'));
 try{await start();if(window&&!window.isDestroyed())await window.loadURL(URL+'/front/home');}
 catch(error){dialog.showErrorBox('LRT Community Hub startup failed',String(error.message));app.quit()}
}).catch(error=>{dialog.showErrorBox('Startup error',String(error));app.quit()});
app.on('window-all-closed',()=>app.quit());
