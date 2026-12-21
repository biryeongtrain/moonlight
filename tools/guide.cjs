// Generate the action bar locally from the same strings as the server. No game assets are replaced.
const fs = require('node:fs'), path = require('node:path');
const {chromium} = require('playwright');
const stage = process.argv[2] === '--stage';
const base = path.resolve(__dirname,'../src/main');
const source = stage ? JSON.parse(fs.readFileSync(0,'utf8')) :
 Object.fromEntries(['Round','Clues','Puzzle','Moonlight','Gallery'].map(k=>[k,fs.readFileSync(path.join(base,'java/kim/biryeong/moonlight/'+k+'.java'),'utf8')]));
const dest = stage ? process.argv[3] : path.join(base,'resources/assets/moonlight');
function strings(field) {
 const body=source.Puzzle.split(field+' = {')[1].split('\n    };')[0];
 return Array.from(body.matchAll(/"(?:[^"\\]|\\.)*"/g),m=>JSON.parse(m[0])).filter(Boolean);
}
const names=strings('NAMES'), hints=strings('HINT');
if (names.length!==11 || hints.length!==33) throw Error('Expected 11 labels and 33 letters');
const letters=Array.from(new Set(Object.values(source).join('').match(/[가-힣]/gu))).sort().join('');
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROME_PATH||undefined});
 try{
 const page=await browser.newPage();
 const {png,providers}=await page.evaluate(({names,hints,letters})=>{
 const png={}, providers=[], canvas=document.createElement('canvas'), c=canvas.getContext('2d');
 let seed=13;
 const rand=()=>((seed=Math.imul(seed,1664525)+1013904223>>>0)/4294967296);
 const gold='#efce8c',moon='#fff2c8',ice='#d7e9fb',edge='#b69965',ink='#081522',tau=2*Math.PI;
 const chr=String.fromCharCode;
 const make=(w,h,s=3)=>{canvas.width=w*s;canvas.height=h*s;c.scale(s,s);c.lineCap='round';c.lineJoin='round'};
 function file(name,chars,height,ascent){
   // Quantize only the dark painted backdrop. This removes canvas dithering noise from the pack.
   if(chars.length===4){
    const im=c.getImageData(0,0,canvas.width,canvas.height), pixels=im.data;
    for(let k=0;k<pixels.length;k+=4)if(pixels[k]<50 && pixels[k+1]<90){
     pixels[k]&=252;pixels[k+1]&=252;pixels[k+2]&=252
    }
    c.putImageData(im,0,0)
   }
   const step=canvas.width/chars.length;
   // The engine clips trailing empty columns when measuring advances.
   for(let i=1;i<=chars.length;i++)if(!c.getImageData(i*step-1,0,1,1).data[3])
    c.putImageData(new ImageData(new Uint8ClampedArray([255,255,255,1]),1,1),i*step-1,0);
   png[name]=canvas.toDataURL().split(',')[1];
   providers.push({type:'bitmap',file:'moonlight:guide/'+name+'.png',height,ascent,chars:[chars]});
 }
 function tiles(id,start,h,y){file(id,Array.from({length:4},(_,i)=>chr(start+i)).join(''),h,y-65)}
 function box(x,y,w,h,col){c.fillStyle=col;c.fillRect(x,y,w,h)}
 function line(x,y,a,b,col,w=.4){c.beginPath();c.moveTo(x,y);c.lineTo(a,b);c.lineWidth=w;c.strokeStyle=col;c.stroke()}
 function circle(x,y,r,col,w=0){c.beginPath();c.arc(x,y,r,0,tau);if(w){c.strokeStyle=col;c.lineWidth=w;c.stroke()}else{c.fillStyle=col;c.fill()}}
 function star(x,y,r,col){
   c.beginPath();for(let i=0;i<8;i++){let t=i*tau/8,a=i%2?.22*r:r;c.lineTo(x+Math.cos(t)*a,y+Math.sin(t)*a*1.42)}
   c.closePath();c.fillStyle=col;c.fill()
 }
 function frame(x,y,w,h,b,col,thick=.42){
   c.beginPath();for(let [a,d] of [[b,0],[w-b,0],[w,b],[w,h-b],[w-b,h],[b,h],[0,h-b],[0,b]])c.lineTo(x+a,y+d);
   c.closePath();c.strokeStyle=col;c.lineWidth=thick;c.stroke()
 }
 function fade(y,h,...colors){const g=c.createLinearGradient(0,y,0,y+h);colors.forEach((s,i)=>g.addColorStop(i/(colors.length-1),s));return g}
 const serif='"AppleMyungjo",serif', sans='"Apple SD Gothic Neo",sans-serif';
 function text(str,x,y,size,color,width,face=serif,align='center',weight=400){
   c.font=weight+' '+size+'px '+face;c.fillStyle=color;c.textAlign=align;c.textBaseline='middle';c.fillText(str,x,y+.28,width)
 }
 function base(h){
   box(0,0,288,h,fade(0,h,'#112a40','#091a2c','#061222'));
   for(let i=0;i<270;i++)circle(rand()*288,rand()*h,.1+rand()*.28,'#bee4ff57');
   for(let layer=0;layer<3;layer++){
    let wave=0;
    for(let x=0;x<288;x+=.33){
     wave=wave*.93+(rand()-.5)*.81;
     let y=h-16+layer*4+wave+Math.sin(x*.113+layer)*2.8+Math.cos(x*.22);
     box(x,y,.35,h-y,['#2f526b47','#29466180','#081322bd'][layer])
    }
   }
   let g=c.createLinearGradient(0,0,288,0);
   for(let [n,a] of [[0,'00'],[.22,'e1'],[.8,'ee'],[1,'3f']])g.addColorStop(n,'#071729'+a);
   box(0,0,288,h,g);
   frame(1,.9,286,h-2,5.5,edge,.6);frame(3,2.8,282,h-5.8,4,'#c3a06561',.36);
   for(const x of [8,280]){star(x,7,1.85,gold);star(x,h-7,1.85,gold)}
 }
 for(let i=0;i<11;i++){
   seed=120;make(288,62);base(62);
   const x=28,y=31;
   let glow=c.createRadialGradient(x,y,5,x,y,25);glow.addColorStop(0,'#ecc78561');glow.addColorStop(1,'#548ed400');box(2,5,52,52,glow);
   circle(x,y,18.25,edge,.34);circle(x,y,15.9,gold,.52);circle(x,y,13.5,'#cdb68080',.35);
   for(let j=0;j<60;j++){let a=j*tau/60,l=j%5?16.7:18.2;line(x+16*Math.cos(a),y+16*Math.sin(a),x+l*Math.cos(a),y+l*Math.sin(a),gold,.33)}
   circle(x,y,11.5,'#0c1d31');circle(x,y,11.55,'#a98459',.35);
   // All eleven phases share the same illuminated limb, with a moving terminator.
   c.save();c.beginPath();c.arc(x,y,11.5,0,tau);c.clip();
   for(let v=-11.5;v<=11.5;v+=.18){
     const u=Math.sqrt(Math.max(0,132.25-v*v));
     const start=Math.cos((i+3)/13*Math.PI)*u;
     box(x-start,y+v,-u+start,.22,fade(15,24,'#fff6ce','#f4d287','#b88645'))
   }
   for(let j=0;j<105;j++)circle(x+rand()*24-12,y+rand()*24-12,rand()*.9,'#78522824');
   c.restore();star(x+7,y-4,2.1,moon);star(x+17,y+5,2.7,gold);star(x-15,y-10,1.8,moon);
   c.save();c.translate(0,2);text(String(i+1).padStart(2,'0'),56,16,10.5,gold,17,'Georgia,serif','left');
   line(73,11.5,73,20.5,edge);
   text(names[i],81,16,11.6,moon,74,serif,'left');
   for(let j=0;j<11;j++){
      let a=168+j*10.25;
      if(j>0)line(a-9,16,a-1,16,j<=i?'#dcbf87':'#65809c',.35);
      if(j===i){circle(a,16,3.9,gold,.43);star(a,16,2.6,moon)}
      else if(j<i)star(a,16,1.85,gold);else circle(a,16,1.12,'#a0b4c9',.52)
   }
   line(55,25,272,25,'#ae91607c');star(55,25,1.35,gold);star(272,25,1.35,gold);
   c.restore();tiles('night'+i,0xe000+4*i,62,62)
 }
 // Under the dimmed results plate, leave the horizon clear of prompts.
 make(288,62);
 const shade=c.createLinearGradient(0,0,288,0);
 for(const [k,a] of [[0,'00'],[.07,'ff'],[.93,'ff'],[1,'00']])shade.addColorStop(k,'#071425'+a);
 box(0,0,288,62,shade);
 for(let i=0;i<85;i++)circle(24+rand()*240,rand()*62,.2+rand()*.38,'#b8d8ff65');
 line(45,46,130,46,edge);line(158,46,243,46,edge);
 for(let x of [45,130,158,243])star(x,46,1.85,gold);
 circle(144,46,6.8,gold);circle(146.3,44.9,6.1,'#071425');star(147,45,2,moon);
 tiles('horizon',0xe030,62,62);
 // A sealed letter is a second independent strip. The control line remains available.
 hints.forEach((message,i)=>{
    seed=32;make(288,44);base(44);
    line(47,7,47,37,'#c8aa7c9c');star(47,22,1.65,gold);
    frame(16,9,19,12,1.3,gold,.75);line(16.4,10,25.5,16,gold,.6);line(34.6,10,25.5,16,gold,.6);
    line(17,20,23,15,gold,.49);line(34,20,28,15,gold,.49);
    circle(25.5,16,2.5,ink);star(25.5,16,2.35,moon);
    text((i%3+1)+' / 3',25.5,31,9.4,gold,30,'Georgia,serif');
    c.font='10.5px '+serif;
    const width=s=>c.measureText(s).width;
    let lines=[message],best=Infinity;
    if(width(message)>211){
      for(let n=1;n<message.length-1;n++)if(message[n]===' '){
        let a=message.slice(0,n),b=message.slice(n+1);
        const score=Math.max(width(a),width(b))+(/[.?!]$/.test(a)?-18:0);
        if(score<best){lines=[a,b];best=score}
      }
    }
    if(lines.some(s=>width(s)>252))throw Error('Shorten letter '+(i+1));
    lines.forEach((s,n)=>text(s,163,22+(lines.length===1?0:(n-.5)*14),10.5,moon,218));
    tiles('letter'+i,0xe040+4*i,44,108)
 });
 // Fixed advances let the server lay out live angles, sigil counts and keycaps deterministically.
 const signs='○△◇≈✧✦→›☾°·';
 const ascii=Array.from({length:94},(_,i)=>chr(33+i)).join('');
 for(let [id,chars,w] of [['hangul',letters+signs,10],['latin',ascii,6]]){
   for(let start=0;start<chars.length;start+=48){
    const part=chars.slice(start,start+48);make(w*part.length,16);
    for(let [n,s] of [...part].entries())
     text(s,w*(n+.5),8,id==='latin'?9.7:10.6,'white',w-.25,id==='latin'?'"Helvetica Neue",sans-serif':sans,'center',500);
    file(id+(start/48),part,16,-37)
   }
 }
 for(const [i,cap,w] of [[0,'F',14],[1,'Shift',26],[2,'Shift + F',41],[3,'우클릭',32],[4,'/힌트',32],[5,'/순위',32],[6,'/월광 도움',54],[7,'/관전 다음',54],[8,'/월광',32],[9,'/관전 목록',54],[10,'/관전',32]]){
   make(w,16);box(.8,1.6,w-1.6,12.8,'#213a4e');frame(.8,1.6,w-1.6,12.8,1.5,gold,.55);
   text(cap,w/2,8,9.1,moon,w-4,sans,'center',600);file('key'+i,chr(0xe0d0+i),16,-37)
 }
 // Optional backing for additional health or armor rows.
 for(let i=0;i<4;i++){
   let asc=21+24*i,h=Math.max(24,asc);
   make(192,h,2);box(0,0,192,24,fade(0,24,'#091628','#142b42','#091628'));line(0,.6,192,.6,edge);for(let k=0;k<55;k++)circle(rand()*192,rand()*24,.25,'#cde7ff85');for(let j=-2;j<=2;j++)star(96+j*15,12,j===0?2.6:1.1,gold);
   file('stack'+i,chr(0xe0e0+2*i)+chr(0xe0e1+2*i),h,asc)
 }
 const advances={' ':4};
 for(let i=-300;i<=300;i++)advances[chr(0xe800+i)]=i;
 providers.push({type:'space',advances});
 return {png,providers};
 },{names,hints,letters});
 fs.mkdirSync(dest+'/font',{recursive:true});fs.mkdirSync(dest+'/textures/guide',{recursive:true});
 for(const [name,data] of Object.entries(png))fs.writeFileSync(dest+'/textures/guide/'+name+'.png',Buffer.from(data,'base64'));
 fs.writeFileSync(dest+'/font/guide.json',JSON.stringify({providers},null,2)+'\n')
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
