import assert from 'node:assert/strict';
import qrcode from 'qrcode-generator';
import {createQrDecoder, scanRegions} from '../src/utils/qrScanner.js';
import {isValidEventPassCode} from '../src/utils/eventRegistration.js';

function createCanvas(){
  const canvas={width:0,height:0};
  let data;
  canvas.getContext=()=>({
    drawImage(source,x,y,w,h,dx,dy,dw,dh){
      data=new Uint8ClampedArray(dw*dh*4);
      for(let j=0;j<dh;j++) for(let i=0;i<dw;i++){
        const a=(Math.min(source.width-1,Math.floor(x+i*w/dw))+Math.min(source.height-1,Math.floor(y+j*h/dh))*source.width)*4;
        const b=(i+j*dw)*4;
        data[b]=source.data[a];data[b+1]=source.data[a+1];data[b+2]=source.data[a+2];data[b+3]=255;
      }
    },
    getImageData(){return {data,width:canvas.width,height:canvas.height};}
  });
  return canvas;
}
function qrImage(raw,{width=640,height=480,scale=6,left=40,top=40,invert=false,rotate=false}={}){
  const qr=qrcode(0,'M');qr.addData(raw);qr.make();const n=qr.getModuleCount();
  const data=new Uint8ClampedArray(width*height*4);data.fill(invert?0:255);
  for(let i=3;i<data.length;i+=4)data[i]=255;
  for(let y=0;y<n;y++)for(let x=0;x<n;x++) if(qr.isDark(y,x)){
    const cx=rotate?n-1-y:x,cy=rotate?x:y;
    for(let j=0;j<scale;j++)for(let i=0;i<scale;i++){
      const pos=((top+cy*scale+j)*width+left+cx*scale+i)*4;data[pos]=data[pos+1]=data[pos+2]=invert?255:0;
    }
  } 
  return {width,height,data};
}
const pass='LRT-PASS:'+'ab'.repeat(32);
const tests=[
 ['normal URL','https://example.com/test?x=1',{}],
 ['arbitrary text','ordinary QR: hello 123',{}],
 ['event pass',pass,{}],
 ['rotated', 'rotated text',{rotate:true}],
 ['inverted','inverted text',{invert:true}],
 ['small off-centre QR in 12MP photo','small QR in corner',{width:4000,height:3000,scale:3,left:3500,top:2500}],
];
for(const [name,value,options] of tests){
  const image=qrImage(value,options);
  const decoder=createQrDecoder({createCanvas,NativeDetector:null});
  let passes=0;
  const result=await decoder.decode(image,image.width,image.height,{onProgress:()=>passes++});
  assert.equal(result?.raw,value,name);
  assert.equal(isValidEventPassCode(result.raw),name==='event pass');
  console.log('PASS',name,'after',passes,'region(s)');
}
const live=qrImage(pass,{width:1920,height:1080,scale:5,left:800,top:450});
const camera=createQrDecoder({createCanvas,NativeDetector:null});
let found;
for(let i=0;i<7 && !found;i++)found=await camera.decode(live,live.width,live.height,{live:true,attempt:i});
assert.equal(found?.raw,pass); console.log('PASS live-frame rotation');
const blank={width:640,height:480,data:new Uint8ClampedArray(640*480*4).fill(255)};
assert.equal(await camera.decode(blank,640,480),null);console.log('PASS no QR');
class NativeFail {static async getSupportedFormats(){return ['qr_code']} async detect(){throw new Error('Unsupported source')}}
let fallback=await createQrDecoder({createCanvas,NativeDetector:NativeFail}).decode(live,1920,1080);
assert.equal(fallback?.raw,pass);console.log('PASS native detector failure falls back to jsQR');
class NativeMultiple {static async getSupportedFormats(){return ['qr_code']} async detect(){return [{rawValue:'a'},{rawValue:pass}]}}
let multi=await createQrDecoder({createCanvas,NativeDetector:NativeMultiple}).decode(live,1920,1080);
assert.equal(multi.multiple,true);console.log('PASS multiple native QR results rejected');
assert.equal(await camera.decode(live,1920,1080,{cancelled:()=>true}),null);console.log('PASS cancellation');
