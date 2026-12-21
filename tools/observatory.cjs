// Moonlight's server UI. All coordinates are GUI pixels. Rebuild like tools/inlays.cjs.
const {chromium}=require('playwright'), fs=require('node:fs'),path=require('node:path');
const staged=process.argv[2]==='--stage';
const copy=JSON.parse(fs.readFileSync(staged?0:path.join(__dirname,'observatory.json'),'utf8'));
const root=staged?process.argv[3]:path.resolve(__dirname,'../src/main/resources/assets/moonlight');
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROME_PATH||undefined});
 try {
 const page=await browser.newPage();
 const {sheets,providers}=await page.evaluate(copy=>{
 const sheets={},providers=[],canvas=document.createElement('canvas'),c=canvas.getContext('2d');
 let seed=82319;
 const rand=()=>((seed=Math.imul(1664525,seed)+1013904223>>>0)/4294967296);
 const chr=String.fromCharCode;
 function init(w,h,s){canvas.width=w*s;canvas.height=h*s;c.scale(s,s);c.lineCap='round';c.lineJoin='round'}
 function save(id,base,n,h,asc,offset=0){
   // A sub-threshold edge pixel fixes the advance of every glyph, even narrow digits.
   const w=canvas.width/n;
   for(let i=1;i<=n;i++){const x=i*w-1;if(!c.getImageData(x,0,1,1).data[3])c.putImageData(new ImageData(new Uint8ClampedArray([255,255,255,1]),1,1),x,0)}
   sheets[id]=canvas.toDataURL().split(',')[1];
   providers.push({type:'bitmap',file:'moonlight:font/'+id+'.png',height:h,ascent:asc,chars:[Array.from({length:n},(_,i)=>chr(base+i+offset)).join('')]});
 }
 const gold='#efd199',pale='#ffedc8',cool='#b3cde4',mint='#a4ecd9',rule='#937c58';
 function rect(x,y,w,h,f){c.fillStyle=f;c.fillRect(x,y,w,h)}
 function grad(y,h,...cols){let g=c.createLinearGradient(0,y,0,y+h);cols.forEach((s,i)=>g.addColorStop(i/(cols.length-1),s));return g}
 function line(x,y,u,v,col,w=.45){c.strokeStyle=col;c.lineWidth=w;c.beginPath();c.moveTo(x,y);c.lineTo(u,v);c.stroke()}
 function ring(x,y,r,col,w=.4,a=0,b=2*Math.PI){c.beginPath();c.arc(x,y,r,a,b);c.strokeStyle=col;c.lineWidth=w;c.stroke()}
 function disk(x,y,r,col){c.fillStyle=col;c.beginPath();c.arc(x,y,r,0,Math.PI*2);c.fill()}
 function star(x,y,r,col){c.beginPath();for(let k=0;k<8;k++){let t=k*Math.PI/4,d=k%2?.23:1;c.lineTo(x+Math.cos(t)*r*d,y+Math.sin(t)*r*d*1.35)}c.closePath();c.fillStyle=col;c.fill()}
 function label(s,x,y,size,col,align='center',face='"Apple SD Gothic Neo",sans-serif',weight=500){
   c.textAlign=align;c.textBaseline='middle';c.font=weight+' '+size+'px '+face;c.fillStyle=col;c.fillText(s,x,y+.35);
 }
 function outline(x,y,w,h,d,col,t=.45){
   c.beginPath();c.moveTo(x+d,y);c.lineTo(x+w-d,y);c.lineTo(x+w,y+d);c.lineTo(x+w,y+h-d);
   c.lineTo(x+w-d,y+h);c.lineTo(x+d,y+h);c.lineTo(x,y+h-d);c.lineTo(x,y+d);c.closePath();c.strokeStyle=col;c.lineWidth=t;c.stroke()
 }
 function sky(){
   c.save();c.beginPath();c.rect(0,0,304,49);c.clip();
   rect(0,0,304,49,grad(0,49,'#07111f','#142941','#52768c','#0c2035'));
   let g=c.createRadialGradient(47,22,3,47,22,58);g.addColorStop(0,'#ffe3aab0');g.addColorStop(.4,'#7fc3d952');g.addColorStop(1,'#25406300');rect(0,0,120,47,g);
   for(let j=0;j<225;j++)disk(rand()*304,rand()*34,.09+rand()*.36,'#e9f6ffa6');
   for(let j=0;j<3;j++)ring(47,23,[14,16,22][j],j==1?'#ffedbfcb':'#e1bf8373',.31);
   for(let j=0;j<72;j++){let t=j*Math.PI/36;line(47+16.1*Math.cos(t),23+16.1*Math.sin(t),47+(j%6?16.9:18)*Math.cos(t),23+(j%6?16.9:18)*Math.sin(t),gold,.32)}
   disk(47,23,11.75,grad(11,24,'#fffbe1','#ffebba','#eca961'));
   for(let j=0;j<280;j++){let a=rand()*Math.PI*2,r=rand()**.5*10.9;disk(47+r*Math.cos(a),23+r*Math.sin(a),rand()*.98,'#ad866019')}
   for(let j=0;j<4;j++){
     let h=0;for(let x=0;x<=304;x+=.25){
       h=h*.96+rand()*.9-.45;
       let y=26+j*3.6+(4*Math.cos((x-44)/12+j*.35)+2*Math.sin(x/6+j)+h)*(.9+j*.08);
       rect(x,y,.3,38-y>0?38-y:0,['#4a637b','#304764','#1c3451','#0c213b'][j])
     }
   }
   rect(0,37,304,12,grad(37,12,'#395974','#102035','#0a1627'));
   for(let j=0;j<350;j++){let x=rand()*304,y=37+rand()*11;line(x,y,x+rand()*10,y,'#b6d9f82f',.3)}
   for(let j=0;j<92;j++){let x=47+(rand()-.5)*rand()*36,y=37+rand()*10;line(x-2,y,x+rand()*6,y,'#ffdf987a',.32)}
   let fade=c.createLinearGradient(67,0,290,0);fade.addColorStop(0,'#07122600');fade.addColorStop(.27,'#081628e3');fade.addColorStop(.62,'#081627eb');fade.addColorStop(1,'#0a192965');rect(0,0,304,50,fade);
   for(const [x,y,r] of [[12,16,1],[68,11,1.2],[31,23,1.65],[47,7,2],[85,22,1.4],[215,8,.8]])star(x,y,r,pale);
   let pts=[[225,21],[241,12],[254,16],[266,25],[277,22],[287,12],[281,29],[266,25]];
   pts.forEach(([x,y],i)=>{if(i)line(...pts[i-1],x,y,'#d5d5ba9d',.4);star(x,y,i%3?1.3:2.25,pale)});
   rect(0,42,304,8,grad(42,8,'#0b182900','#0a1729'));
   c.restore()
 }
 function panel(hints){
   seed=82319;init(304,208,3);
   rect(0,0,304,208,grad(0,208,'#091629','#0d1b2d','#071220'));sky();
   label(copy.title,152,19,15.5,pale,'center','"AppleMyungjo",serif',400);
   label(copy.verse,152,36,7.8,'#d1e2f3','center','"AppleMyungjo",serif',400);
   outline(1.4,1.4,301.2,205.2,5,gold,.55);outline(3.3,3.3,297.4,201.4,4,'#c2a1758c',.3);
   for(let x of [9,295]){star(x,9,2.6,gold);star(x,199,2.6,gold);line(x,14,x,32,'#e1c18893');line(x,176,x,194,'#e1c18893')}
   for(let y of [48,64,144,184]){line(12,y,292,y,'#b89b6990');star(12,y,1.35,gold);star(292,y,1.35,gold)}
   for(let y of [80,96,112,128])line(18,y,286,y,'#a4bfd12f',.35);
   label(copy.rank,30,56,8,cool);label(copy.player,54,56,8,cool,'left');
   label(copy.time,198,56,8,hints?cool:gold);label(copy.hints,266,56,8,hints?gold:cool);
   star(hints?252:176,56,2.2,gold);
   rect(13,146,278,20,grad(146,20,'#16313d','#102734'));line(13,146,13,166,mint,.9);
   label(copy.personal,26,156,8.7,mint,'left');label(copy.current,26,175,8.4,gold,'left');
   line(151,189,151,199,'#c6ae7a90');
   for(let [x,w,s,cap] of [[66,14,'F',hints?copy.byTime:copy.byHints],[169,25,'Shift',copy.close]]){
    outline(x,189,w,11,1.4,rule,.5);label(s,x+w/2,194,7.5,pale);label(cap,x+w+5,194,7.5,'#cbdaed','left')
   }
   const plate=c.getImageData(0,0,912,624);
   // Halve the plate and tile within the vanilla 256 px glyph atlas limit.
   for(let row=0;row<2;row++){
    init(76,26,9);const a=document.createElement('canvas');a.width=912;a.height=624;a.getContext('2d').putImageData(plate,0,0);
    c.imageSmoothingQuality='high';c.drawImage(a,0,row*312,912,312,0,0,76,26);
    save((hints?'hints':'time')+row,0xe000+(hints?8:0)+row*4,4,26,23-row*26)
   }
 }
 panel(false);panel(true);
 // Cover the world outside the plate without changing any global GUI textures.
 init(172,104,1);
 let veil=c.createRadialGradient(86,52,12,86,52,88);
 veil.addColorStop(0,'#03091983');veil.addColorStop(.48,'#030918cb');veil.addColorStop(1,'#010410ef');
 rect(0,0,172,104,veil); c.clearRect(67,39,38,26);
 save('veil',0xe015,1,208,101);

 // Digit positions use whole GUI units. Private codepoints avoid digit reordering.
 const fields='0123456789:./-?ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz_';
 [72,88,104,120,136,156,174].forEach((y,row)=>{
   let asc=67-y/2,h=Math.max(asc,7),n=row<5?fields.length:15;
   init(n*3,h,6);
   for(let j=0;j<n;j++){
    let x=3*j+1.5;
    c.font=j<15?'500 5.1px Menlo,monospace':'500 5.45px "Avenir Next",sans-serif';c.fillStyle='#fff';c.textAlign='center';c.textBaseline='middle';c.fillText(fields[j],x,3.12,2.84);
   }
   save('ledger'+row,0xe100+row*128,n,h,asc);
 });
 const badges=[
   [copy.waiting,104,104,7.9],[copy.newPlayer,156,94,8.1],
   [copy.partial,174,100,7.2],[copy.place,156,10,8],[copy.people,156,10,8],[copy.count,156,10,8],[copy.count,174,10,8],
   [copy.unfinished,174,122,7.9]
 ];
 badges.forEach(([s,y,w,size],i)=>{
   const asc=67-y/2,h=Math.max(asc,7);
   init(w/2,h,Math.min(6,Math.floor(252/(w/2))));
   label(s,w/4,3,size/2,'white','center','"Apple SD Gothic Neo",sans-serif',500);
   save('note'+i,0xe020+i,1,h,asc);
 });
 init(204,20,3);
 rect(0,0,204,20,grad(0,20,'#081326','#112338','#081727'));
 outline(.65,.55,202.7,18.9,4,'#d3b785',.45);line(7,17.7,197,17.7,'#97805d6e',.3);
 for(const x of [7,197])star(x,10,1.5,gold);
 ring(20,9.6,6.5,'#a68e65',.43);
 disk(20,9.6,4.9,gold);disk(21.9,8,4.5,'#112338');
 star(22.2,8.7,1.65,pale);
 label(copy.clock,32,9.5,8.2,gold,'left');
 line(114,5,114,15,rule,.43);star(114,10,1.35,gold);
 // Inked envelope and seal
 outline(125,6.2,11,7.5,1.2,gold,.65);line(125.5,7,130.5,10.6,gold,.72);line(135.5,7,130.5,10.6,gold,.72);disk(130.5,10.4,1.1,gold);
 label(copy.hints,141,9.5,8.2,gold,'left');
 save('clock',0xe010,3,20,7);
 init(6*11,12,3);
 for(let i=0;i<11;i++)label(fields[i],i*6+3,5.65,9.7,'#fff','center','Menlo,monospace',500);
 save('digits',0xe030,11,12,3);
 const advances={};
 for(let i=-220;i<=220;i++) advances[chr(0xe800+i)]=i;
 providers.push({type:'space',advances});
 return {sheets,providers};
 },copy);
 fs.mkdirSync(root+'/textures/font',{recursive:true});fs.mkdirSync(root+'/font',{recursive:true});
 for(const [name,data] of Object.entries(sheets))fs.writeFileSync(root+'/textures/font/'+name+'.png',Buffer.from(data,'base64'));
 fs.writeFileSync(root+'/font/observatory.json',JSON.stringify({providers},null,2)+'\n')
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
