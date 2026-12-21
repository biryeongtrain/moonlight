// Original procedural inlays. Run with Node + Playwright to regenerate the shipped assets.
// CHROME_PATH may select a system Chrome. No textures or fonts are downloaded.
const fs=require('node:fs'),path=require('node:path');
const {chromium}=require('playwright');
const root=path.join(__dirname,'../src/main/resources/assets/moonlight');
// The copy editor stages only the plaques it needs, without overwriting unrelated art.
const plaques=process.argv[2]==='--poems';
const java=plaques?'':fs.readFileSync(path.join(__dirname,'../src/main/java/kim/biryeong/moonlight/Puzzle.java'),'utf8');
const {verse,names,rooms}=plaques?JSON.parse(fs.readFileSync(0,'utf8')):{
  verse:JSON.parse('['+java.match(/VERSE\s*=\s*\{([\s\S]*?)\n\s*\};/)[1]+']'),
  names:JSON.parse('['+java.match(/NAMES\s*=\s*\{([\s\S]*?)\n\s*\};/)[1]+']')
};
(async()=>{
const browser=await chromium.launch({executablePath:process.env.CHROME_PATH||undefined});
try{
 const page=await browser.newPage();
 const images=await page.evaluate(({verse,names,rooms})=>{
  const canvas=document.createElement('canvas'),out={},c=canvas.getContext('2d');
  let seed=537181;
  const rnd=()=>((seed=Math.imul(seed,1664525)+1013904223>>>0)/4294967296);
  const create=(w=256,h=w)=>{canvas.width=w;canvas.height=h;c.lineCap='round';c.lineJoin='round'};
  const save=name=>{out[name]=canvas.toDataURL().split(',')[1]};
  const tau=Math.PI*2,metal='#f1ce8c',ivory='#fff3d6';
  const colors=['#8996b0','#ff5746','#4de581','#ffd559','#549eff','#f688db','#58eaea','#fff4d8'];
  function disk(x,y,r,f,s,w=1,a=0,b=tau){
    c.beginPath();c.arc(x,y,r,a,b);
    if(f){c.fillStyle=f;c.fill()}if(s){c.strokeStyle=s;c.lineWidth=w;c.stroke()}
  }
  const line=(x,y,a,b,col,w=1)=>{c.beginPath();c.moveTo(x,y);c.lineTo(a,b);c.strokeStyle=col;c.lineWidth=w;c.stroke()};
  const box=(x,y,w,h,f)=>{c.fillStyle=f;c.fillRect(x,y,w,h)};
  const grad=(x,y,X,Y,...arr)=>{let g=c.createLinearGradient(x,y,X,Y);arr.forEach((s,i)=>g.addColorStop(i/(arr.length-1),s));return g};
  const halo=(x,y,r,col)=>{let g=c.createRadialGradient(x,y,0,x,y,r);g.addColorStop(0,col);g.addColorStop(1,col.slice(0,7)+'00');disk(x,y,r,g)};
  function letter(s,x,y,sz,col,max=9999,serif=true){
   c.font=(serif?'':'600 ')+sz+'px '+(serif?'"AppleMyungjo", "Noto Serif KR",serif':'"Apple SD Gothic Neo","Noto Sans KR",sans-serif');
   c.textAlign='center';c.textBaseline='middle';c.fillStyle=col;c.fillText(s,x,y,max);
  }
  const star=(x,y,r,col)=>{line(x-r,y,x+r,y,col,1.8);line(x,y-1.7*r,x,y+1.7*r,col,1.8);disk(x,y,r*.36,col)};
  function bezel(x,y,r,col,n=120){
   [1,.964,.86].forEach((k,i)=>disk(x,y,k*r,null,col,i===0?2.2:1));
   for(let i=0;i<n;i++){
    let a=i*tau/n,s=Math.cos(a)*r,t=Math.sin(a)*r,l=i%5===0?.86:.92;
    line(x+l*s,y+l*t,x+s*.963,y+t*.963,col,i%5===0?2:1);
   }
   for(let a=0;a<8;a++)star(x+Math.cos(a*tau/8)*r*.875,y+Math.sin(a*tau/8)*r*.875,r*.026,col);
  }
  // Painted astronomical vault and four distant ridges.
  for(let k=0;k<4;k++){
   create(1536,1024);
   const night=['#173452','#1b1d39','#1e4140','#372236'][k],dawn=['#886141','#3c638a','#4d7379','#af6e5c'][k];
   box(0,0,1536,1024,grad(0,0,0,1024,'#040712',night,dawn));
   for(let i=0;i<3300;i++){
    const x=rnd()*1536,y=rnd()*800;
    if(i%80===0){halo(x,y,24,'#c5dfff38');star(x,y,2+rnd()*3,'#c6dbef')}
    else disk(x,y,rnd()*1.55,'rgba(200,225,255,'+rnd()*.84+')');
   }
   const x=[768,1140,410,768][k],y=[450,370,381,528][k],r=[242,123,98,187][k];
   halo(x,y,r*2.3,k===3?'#ffac75af':'#ffd88c80');
   for(let a=0;a<5;a++){
    c.beginPath();c.ellipse(x,y,395+29*a,109+a*8,.39*(a-2),0,tau);c.strokeStyle='#e9c78474';c.lineWidth=1;c.stroke();
   }
   bezel(x,y,r*1.36,'#dcb66f93',180);
   disk(x,y,r,grad(x-r,y-r,x+r,y+r,'#ffffed','#f7d297','#a6613c'));
   c.save();c.beginPath();c.arc(x,y,r,0,tau);c.clip();
   for(let j=0;j<430;j++)disk(x+(rnd()-.5)*r*2,y+(rnd()-.5)*r*2,1+rnd()**3*r*.22,'#66422913');
   if(k>0)disk(x+[0,-47,66,0][k],y+(k===3?0:-9),r*.969,night);
   c.restore();
   for(let m=0;m<4;m++){
    c.beginPath();c.moveTo(0,1024);let a=0;
    for(let j=0;j<=1536;j++){
     a=.96*a+6*(rnd()-.5);
     const h=698+m*76-130*Math.abs((j/768)-1)+54*Math.sin(j*.013+m*2)+19*Math.sin(j*.051-m*5)+a;
     c.lineTo(j,h);
     if(m===2&&rnd()<.18){const l=6+rnd()*50;c.lineTo(j+3,h-l);c.lineTo(j+5,h)}
    }
    c.lineTo(1536,1024);c.fillStyle=['#283c50','#16283a','#0f1929','#070f19'][m];c.fill();
   }
   for(let j=0;j<480;j++){
    let x=rnd()*1536,y=866+rnd()*156;
    line(x,y,x+4+rnd()*57,y,j%9?'#2f63804a':'#ffd47d73',.5+rnd()*1.6)
   }
   for(let s of [1,-1]){
    c.save();if(s===-1){c.translate(1536,0);c.scale(-1,1)}
    for(let t=0;t<6;t++){
     let left=20+17*t;
     c.beginPath();c.moveTo(left,1024);c.lineTo(left,416);c.quadraticCurveTo(left,119,762,-121+20*t);c.lineTo(0,0);c.lineTo(0,1024);
     c.fillStyle='#090f19';c.fill();c.strokeStyle=t%2?'#b49862':'#544533';c.lineWidth=t%2?2:6;c.stroke()
    }
    c.restore();
   }
   save('sky'+k);
  }
  create(512);
  bezel(256,256,249,metal,180);bezel(256,256,158,'#edc48498',90);
  for(let a=0;a<12;a++){
    c.save();c.translate(256,256);c.rotate(a*tau/12);
    line(0,0,0,223,'#ffe0a17d',2);line(-23,158,0,207,metal,1);line(0,207,23,158,metal,1);
    disk(0,192,7,ivory);c.restore();
  }
  save('astrolabe');
  create(256,1024);box(0,0,256,1024,grad(0,0,256,0,'#020612','#112b43','#162637','#122038','#030712'));
  for(let s of [6,15,32,224,241,250])line(s,0,s,1024,metal,s===15||s===241?4:1);
  for(let i=0;i<135;i++)star(41+174*rnd(),rnd()*1024,1+rnd()*2,'#c6cee8aa');
  bezel(128,380,99,metal,48);disk(128,380,60,ivory);disk(156,364,62,'#11263d');
  for(let a of [0,1]){let y=a?512:0;line(128,y,128,y+261,metal,2);star(128,y+144,20,metal)}
  for(let j=0;j<5;j++){line(32,805+j*19,128,921+j*19,metal,1.5);line(128,921+j*19,224,805+j*19,metal,1.5)}save('banner');
  for(let i=0;i<8;i++){
   create();const col=colors[i];
   disk(128,128,122,'#091221',metal,3);
   bezel(128,128,118,col,72);halo(128,128,101,col+'8a');
   if(i===0){disk(128,128,62,'#080914');disk(128,128,59,null,'#627288',3)}
   else {
    const n=[1,2,4].filter(v=>i&v);const radius=n.length===1?48:n.length===2?32:25;
    n.forEach((v,k)=>{
     c.save();c.translate(128+(k-(n.length-1)/2)*(radius*2.23),128);c.scale(radius/40,radius/40);
     c.beginPath();
     if(v===1){c.moveTo(0,-43);c.lineTo(-39,30);c.lineTo(39,30);c.closePath()}
     if(v===2){c.moveTo(0,-44);c.lineTo(35,0);c.lineTo(0,44);c.lineTo(-35,0);c.closePath()}
     if(v===4)for(let j of [-13,14]){c.moveTo(-39,j);c.bezierCurveTo(-12,j-38,15,j+36,39,j)}
     c.strokeStyle=col;c.lineWidth=10;c.stroke();c.restore();
    })
   }
   save('disc'+i);
   if(i){
    create(256,32);box(10,10,236,12,col);disk(10,16,6,col);disk(246,16,6,col);
    line(16,15,240,15,'#ffffffbd',2);save('stroke'+i);
   }
  }
  create();bezel(128,128,123,metal,72);save('ring');
  create(128);star(64,64,34,ivory);halo(64,64,61,'#fff5cdab');save('star');
  create(128);halo(64,64,64,'#fffab1d0');star(64,64,23,ivory);save('glow');
  create(128);box(0,0,128,128,'#ffedce');save('line');
  // Graduated brass rails and a carved brass lip on the console.
  create(192,1024);
  box(50,0,92,1024,grad(50,0,142,0,'#151422','#5e462e','#131929','#1e2335','#5e462e','#151422'));
  for(let x of [49,57,135,143])line(x,0,x,1024,metal,2);
  for(let j=0;j<100;j++){let y=7+10*j;line(63,y,j%5?69:80,y,metal,1);line(129,y,j%5?123:112,y,metal,1);}
  for(let y of [62,315,566,819]){bezel(96,y,52,metal,36);disk(96,y,35,'#0d1622');star(96,y,11,ivory)}
  save('rail');
  create(1024,128);
  box(0,0,1024,128,grad(0,0,0,128,'#94704d','#231d21','#090f17','#111323','#3b2b24','#120e17'));
  for(let y of [6,12,26,101,118])line(0,y,1024,y,'#e4bd7e',1.4);
  for(let j=0;j<=24;j++){
    const x=j*1024/24;
    line(x,64,x+21,28,'#795b39',2);line(x,64,x+21,100,'#795b39',2);
    line(x,64,x-21,28,'#795b39',2);line(x,64,x-21,100,'#795b39',2);
    star(x,64,j%3?4:12,metal);
  }
  save('lip');
  create(512);disk(256,256,224,'#f5e0bc');disk(256,256,218,'#091324');bezel(256,256,252,'#f9cf94');save('eclipse');
  for(let mask=0;mask<8;mask++){
    create(1024,768);
    const blue=mask&4,red=mask&1,green=mask&2;
    const tendrils=rnd;let z=1654;const rand=()=>((z=Math.imul(z,1664525)+1013904223>>>0)/4294967296);
    box(0,0,1024,768,blue?grad(0,0,0,768,'#030617','#214772','#10263f'):grad(0,0,0,768,'#070707','#424242','#1e1e1e'));
    for(let i=0;i<1200;i++)disk(rand()*1024,rand()*600,rand()*1.3,'#ffffff92');
    halo(512,285,261,blue?'#9fdaff81':'#dddddd84');
    disk(512,285,137,grad(393,145,604,410,'#ffffff','#d3d3d3','#949494'));
    for(let i=0;i<200;i++){
      let a=rand()*tau,r=rand()*117;disk(512+Math.cos(a)*r,285+Math.sin(a)*r,rand()**2*16,'#31313113');
    }
    bezel(512,285,177,'#e2e2e299');
    for(let i=0;i<4;i++){
      c.beginPath();c.moveTo(0,654);for(let x=0;x<=1024;x+=3)c.lineTo(x,433+45*i-110*Math.abs(x-512)/512+Math.cos(x*.013+i*2)*64+rand()*14);
      c.lineTo(1024,656);c.fillStyle=(blue?['#496780','#294659','#1d3956','#0e233b']:['#616161','#464646','#313131','#171717'])[i];c.fill()
    }
    box(0,650,1024,118,blue?'#102345':'#191919');
    for(let i=0;i<340;i++){
      let x=rand()*1024,y=651+rand()*117;
      line(x,y,x+rand()*52,y,Math.abs(x-506)<80?'#ffffff67':blue?'#5dacefa6':'#b9b9b977',rand()*3)
    }
    function branch(x,y,angle,len,depth){
      let a=x+Math.cos(angle)*len,b=y+Math.sin(angle)*len;
      line(x,y,a,b,'#181818',Math.pow(depth,1.65)*1.4+1);
      line(x+1,y-3,a+2,b-2,'#848484',depth*.5+.6);
      if(depth<3){
        for(let i=0;i<6;i++){
          c.save();c.translate(a+rand()*48-24,b+rand()*43-21);c.rotate(rand()*5);
          c.beginPath();c.ellipse(0,0,6+rand()*15,3+rand()*5,0,0,tau);c.fillStyle=green?['#61ac78','#309565','#155740'][i%3]:['#8f8f8f','#767676','#363636'][i%3];c.fill();c.restore();
        }
      }
      if(depth===0){
        const r=6+rand()*6;
        for(let i=0;i<5;i++){const t=i*tau/5;disk(a+Math.cos(t)*r,b+Math.sin(t)*r,r*.86,red?['#ea5559','#b63342','#ff9891'][i%3]:['#8c8c8c','#5a5a5a','#bcbcbc'][i%3])}
        star(a,b,r*.56,red?'#ffdee2':'#e4e4e4');
        return;
      }
      branch(a,b,angle+rand()*.97-.52,len*(.67+rand()*.25),depth-1);
      branch(a,b,angle+(rand()>.5?1:-1)*(.5+rand()*.42),len*(.55+rand()*.36),depth-1);
    }
    for(let k of [0,1]){
     c.save();if(k){c.translate(1024,0);c.scale(-1,1)}
     branch(-26,586,-1.16,159,6);branch(-19,552,-.37,115,5);branch(14,202,-.32,92,5);
     c.restore()
    }
    for(let i=0;i<55;i++){const x=rand()*1024,y=450+rand()*312;disk(x,y,rand()*3.8,red?'#ff8185':'#e0e0e0')}
    save('garden'+mask)
  }
  for(let r=1;r<=11;r++){
    if(rooms && !rooms.includes(r))continue;
    create(1024,192);
    box(0,0,1024,192,grad(0,0,1024,0,'#060c1600','#060c16f5','#060c16f5','#060c16f5','#060c1600'));
    const col=r===2?'#dddddd':metal, ink='#fffef5';
    line(5,40,281,40,col,2);line(743,40,1019,40,col,2);star(288,40,9,col);star(736,40,9,col);
    const title=String(r).padStart(2,'0')+'   /   '+names[r];
    if(r===1){
      letter('01',430,39,46,col,100);
      letter(names[r],628,39,46,col,172);
    }else letter(title,512,39,46,col,420);
    // Break at a sentence boundary, or the nearest space for a long single sentence.
    const words=verse[r].trim();
    const cuts=Array.from(words.matchAll(/ +/g),m=>m.index);
    const balance=i=>Math.abs(i-words.length*.5);
    const stop=cuts.find(i=>/[.!?]/.test(words[i-1]));
    const split=stop??(words.length>28?cuts.sort((a,b)=>balance(a)-balance(b))[0]:null);
    const lines=split?[words.slice(0,split),words.slice(split).trim()]:[words];
    lines.forEach((s,j)=>{
      const y=lines.length===1?126:98+j*51;
      if(r!==1){letter(s,512,y,39,ink,958);return}
      // Leave an open gutter for the shaft of light crossing the first plaque.
      const breaks=Array.from(s.matchAll(/ +/g),m=>m.index);
      const pivot=breaks.sort((a,b)=>Math.abs(a-s.length/2)-Math.abs(b-s.length/2))[0];
      c.font='39px "AppleMyungjo", "Noto Serif KR",serif';
      c.fillStyle=ink;c.textBaseline='middle';c.textAlign='right';
      c.fillText(pivot?s.slice(0,pivot):s,473,y,431);
      if(pivot){c.textAlign='left';c.fillText(s.slice(pivot).trim(),551,y,431)}
    });
    save('poem'+r)
  }
  if(rooms)return out;
  // The same gold seal is used wherever a comparison agrees.
  for(const [kind,col] of [['clear',ivory],['cross','#ffaf86']]){
    create();disk(128,128,116,null,col,7);
    disk(128,128,106,null,col,2);
    if(kind==='clear'){
      for(const [x,y] of [[128,18],[128,238],[18,128],[238,128]]){
        halo(x,y,25,'#ffcd6180');star(x,y,12,ivory)
      }
    }else{
      for(let k=0;k<4;k++){
        const t=tau*(k+.5)/4;
        line(128+Math.cos(t)*62,128+Math.sin(t)*62,128+Math.cos(t)*112,128+Math.sin(t)*112,col,12)
      }
    }
    save('cue'+kind)
  }
  create();disk(128,128,119,'#091120',metal,3);
  disk(128,128,94,null,'#998873',2);
  for(let a=0;a<4;a++){let t=tau*a/4;disk(128+94*Math.cos(t),128+94*Math.sin(t),6,metal)}
  save('cuenight');
  disk(128,128,82,ivory);disk(151,110,66,'#091120');
  star(167,91,13,ivory);save('cuemoon');
  create(192);
  for(let d of [0,56]) {
    line(30+d,40,94+d,96,'#372515',22);line(94+d,96,30+d,152,'#372515',22);
    line(30+d,40,94+d,96,ivory,12);line(94+d,96,30+d,152,ivory,12)
  }
  save('cuetrack');
  create();bezel(128,128,121,metal,36);
  for(let k=0;k<3;k++){
    const x=k===0?89:167,y=k===2?89:167;
    box(x-33,y-33,66,66,'#ebdfc5');
    box(x-27,y-27,54,54,'#192433');
  }
  star(89,89,13,ivory);save('cuecorner');
  create(384);bezel(192,192,178,metal,48);
  for(let j of [-1,1]){
    line(192,75,192+54*j,120,ivory,9);line(192+54*j,120,192+42*j,240,ivory,9);
    line(192+42*j,240,192,282,ivory,9);
  }
  line(138,120,246,120,ivory,6);line(150,240,234,240,ivory,6);
  halo(192,180,61,'#ffd38c9c');star(192,180,20,ivory);save('cuelamp');
  create(256);
  disk(128,128,116,null,metal,4);disk(128,128,103,null,ivory,2);
  for(let k=0;k<8;k++)star(128+110*Math.cos(k*tau/8),128+110*Math.sin(k*tau/8),k%2?6:11,ivory);
  save('cuehalo');
  // Room 05. Marks record the number of arrivals, never the target spectrum.
  const frost='#d8f5ff';
  for(const capacity of [1,2])for(let arrived=0;arrived<=3;arrived++){
    create(512,128);
    const n=Math.max(capacity,arrived);
    for(let sign of [-1,1]){
      line(256+sign*242,64,256+sign*(n*61+4),64,metal,3);
      disk(256+sign*231,64,6,metal);
    }
    for(let i=0;i<n;i++){
      const x=256+(i-(n-1)*.5)*122,on=i<arrived,overflow=i>=capacity;
      const col=overflow?'#ff805f':on?ivory:metal;
      disk(x,64,54,'#08132af2',col,4);
      if(on)halo(x,64,53,col+'b5');
      c.beginPath();
      for(let j=0;j<8;j++){
        const r=j%2?13:40;
        c.lineTo(x+Math.sin(j*tau/8)*r,64-Math.cos(j*tau/8)*r);
      }
      c.closePath();c.strokeStyle=col;c.lineWidth=5;c.stroke();
      if(on){c.fillStyle=col;c.fill()}
      if(overflow)line(x-35,99,x+35,29,'#ff805f',8);
    }
    save('twins'+capacity+arrived);
  }
  for(let awake of [false,true]){
    create(384);disk(192,192,186,'#080f20',metal,4);
    bezel(192,192,180,awake?frost:'#a8a593',64);
    if(awake){
      halo(192,192,160,'#6a9fae9d');
      for(let dy of [-31,31]){
        c.beginPath();c.moveTo(88,192+dy);
        c.bezierCurveTo(140,192+dy-85,244,192+dy+85,296,192+dy);
        c.lineWidth=19;c.strokeStyle=frost;c.stroke();
      }
      star(192,85,13,ivory);star(192,299,13,ivory);
    }else{
      for(let i=1;i<=3;i++)disk(192,192,i*38,null,'#667888',3);
      star(192,192,12,metal);
    }
    save(awake?'twinswater':'twinsquiet');
  }
  create(384);bezel(192,192,181,metal,48);halo(192,192,156,'#b3e8ff50');
  for(const f of [1,.83]){
    c.beginPath();c.moveTo(192,192-135*f);c.lineTo(192+117*f,192+68*f);
    c.lineTo(192-117*f,192+68*f);c.closePath();
    c.strokeStyle=frost;c.lineWidth=f===1?9:3;c.stroke();
  }
  line(192,57,192,192,metal,4);line(75,260,192,192,metal,4);line(309,260,192,192,metal,4);
  star(192,192,14,ivory);save('twinsprism');
  create(512,768);
  const path=(a,b,x,y)=>line(a,b,x,y,ivory,23);
  path(94,62,94,299);path(94,299,282,299);path(282,62,282,299);path(94,177,282,177);path(407,37,407,335);
  path(111,486,400,486);path(256,486,99,701);path(256,486,411,701);save('debt');
  create(256);
  bezel(128,128,123,'#cecece',72);save('ashring');
  for(let a=0;a<2;a++){
    const g=a?'#d0d0d0':metal,h=a?'#424242':'#102441';
    create(384,1024);
    c.beginPath();c.moveTo(380,0);c.lineTo(380,1024);c.lineTo(216,1024);
    c.lineTo(216,431);c.quadraticCurveTo(215,183,-50,67);c.lineTo(-50,0);c.closePath();
    c.fillStyle=grad(0,0,358,0,'#090b0c',h,'#090b0c');c.fill();
    for(let i=0;i<9;i++){
     const d=i*6;c.beginPath();c.moveTo(214+d,1010);c.lineTo(214+d,440);
     c.quadraticCurveTo(212+d,189-d,-15,86-d);c.strokeStyle=i===0||i===4?g:a?'#777777':'#7e603e';c.lineWidth=i%2?3:1.4;c.stroke();
    }
    for(let i of [265,271,284,346,351,360,374])line(i,68,i,1023,g,2);
    bezel(309,152,76,g);
    disk(309,152,46,g);disk(325,144,42,h);
    for(let k=0;k<5;k++){
     const y=326+k*129;
     line(314,y-55,342,y,g,2);line(314,y-55,287,y,g,2);line(314,y+55,342,y,g,2);line(314,y+55,287,y,g,2);star(314,y,10,g);
    }
    save(a?'asharch':'arch');
    create(128,1024);
    for(let i=3;i<705;i+=18){c.beginPath();c.ellipse(64,i,i%4?5:2,13,0,0,tau);c.strokeStyle=g;c.lineWidth=2;c.stroke()}
    disk(64,707,16,h,g,3);line(64,706,64,961,g,3);
    const lamp=a?'#ffffff':'#ffcb75';
    halo(64,812,64,lamp+'ce');c.fillStyle=grad(0,752,0,861,lamp,'#ffffff',lamp);
    c.beginPath();c.moveTo(64,749);c.lineTo(92,800);c.lineTo(64,864);c.lineTo(36,800);c.fill();
    for(let side of [-1,1]){
     line(64,711,64+side*54,800,g,4);line(64+side*54,800,64,895,g,4);
     line(64,741,64+side*32,800,g,2);line(64+side*32,800,64,871,g,2);
    }
    disk(64,916,6,lamp);star(64,959,11,lamp);save(a?'ashlamp':'hanging');
  }
  for(let i=0;i<4;i++){
    create(384,640);
    let seed=303;
    const rand=()=>((seed=Math.imul(seed,1664525)+1013904223>>>0)/4294967296);
    for(let j=0;j<8;j++){
     const y=192+j*47,x=332-j*24;
     line(374,578,x,y,'#080808',12);line(371,570,x,y,'#646464',2);
     line(x,y,x-93,y-69,'#151515',6);
     for(let g=0;g<13;g++){
      c.save();c.translate(x-rand()*95,y+rand()*70-78);c.rotate(rand()*4);
      c.beginPath();c.ellipse(0,0,6+rand()*14,4+rand()*4,0,0,tau);c.fillStyle=(i&2)?'#468366':'#6c6c6c';c.fill();c.restore()
     }
     for(let t=0;t<6;t++){
      const cx=x-rand()*139,cy=y-rand()*110;
      for(let b=0;b<5;b++){
       disk(cx+Math.cos(tau*b/5)*9,cy+Math.sin(tau*b/5)*9,9,(i&1)?(t%2?'#be2a44':'#fa838e'):(t%2?'#595959':'#bdbdbd'));
      }
      star(cx,cy,3,'#eeeeee');
     }
    }
    save('sprig'+i);
  }
  create(1024,768);
  box(0,0,1024,768,grad(0,0,0,768,'#02081a','#1d4261','#d89a63'));
  for(let i=0;i<2300;i++)disk(rnd()*1024,rnd()*650,rnd()**2*1.7,'#fcf5df81');
  halo(512,542,470,'#ffce8bdb');
  for(let i=0;i<4;i++)bezel(512,558,166+88*i,metal,168);
  for(let i=0;i<32;i++){
    const t=i*tau/32;line(512+158*Math.sin(t),558+158*Math.cos(t),512+465*Math.sin(t),558+465*Math.cos(t),'#fff5c62e',1);
  }
  disk(512,558,134,ivory);box(371,550,282,218,ivory);save("portal");

  for(let i=1;i<=9;i++){
    create(128); letter(String(i),64,67,94,ivory,115);save("number"+i);
  }
  create(128);box(0,0,128,128,"#08091a");save("shade");
  // Brass, iron and opal surface maps for the freestanding instruments.
  for(let ash of [false,true]){
    let gold=ash?'#d1d1d1':metal;
    create(256);
    box(0,0,256,256,grad(0,0,256,256,'#0f161e','#34404b','#172028','#0a1118'));
    for(let j=0;j<11000;j++)disk(rnd()*256,rnd()*256,1.4*rnd(),j%2?'#05060a26':'#c8c2ac0c');
    for(let w of [5,11,30]){c.lineWidth=w===5?5:2;c.strokeStyle=gold;c.strokeRect(w,w,256-2*w,256-2*w)}
    for(let i=0;i<4;i++){c.translate(256,0);c.rotate(Math.PI/2);
      for(let j=0;j<15;j++)line(16+16*j,16,24+16*j,24,gold,2);
      line(30,92,92,30,gold,2);disk(36,36,5,gold);star(59,59,8,gold)
    }
    bezel(128,128,85,gold,72);disk(128,128,63,'#10151e',gold,3);
    for(let i=0;i<8;i++){c.translate(128,128);c.rotate(Math.PI/4);line(0,57,-13,14,gold,2);line(0,57,13,14,gold,2);c.translate(-128,-128)}
    star(128,128,20,ivory);save(ash?'ashcase':'case');
    create(128);box(0,0,128,128,ash?grad(0,0,128,128,'#888','#eee','#888','#bbb'):grad(0,0,128,128,'#68452a','#dfad59','#ffe1ac','#b28445','#58381c'));
    for(let j=0;j<150;j++)line(0,rnd()*128,128,rnd()*128,'#42331216');
    save(ash?'silver':'gold');
  }
  for(let i=0;i<8;i++){
    create(128);box(0,0,128,128,colors[i]);halo(64,64,77,'#ffffffcc');
    for(let n=0;n<14;n++)line(n*10,0,n*10,128,'#ffffff40',2);
    save('opal'+i);
  }
  create(768,1024);
  c.beginPath();c.moveTo(0,1024);c.lineTo(0,338);c.bezierCurveTo(0,184,203,62,384,0);c.bezierCurveTo(565,62,768,184,768,338);c.lineTo(768,1024);c.clip();
  box(0,0,768,1024,grad(0,0,0,1024,'#04091d','#182648','#1f627b','#edbc74'));
  for(let n=0;n<2200;n++)disk(rnd()*768,rnd()*980,1.7*rnd(),'#e7f9ffb4');
  halo(384,427,331,'#ffe2bb99');disk(384,427,112,ivory);disk(344,409,108,'#152542');
  bezel(384,427,175,metal);
  for(let n=0;n<19;n++){
    let x=n*48-50,y=685+Math.sin(n*.71)*147;
    box(x,y,64,512,'#0f1626');
    for(let k=0;k<20;k++)if(rnd()<.51)box(x+6+(k%3)*14,y+13+24*Math.floor(k/3),4,10,'#ffdc9c');
    line(x+32,y-50,x+32,y,'#101428',4)
  }
  for(let x of [12,25,172,596,743,756])line(x,0,x,1024,'#0c101d',11);
  for(let y of [644,943,980])line(0,y,768,y,metal,5);
  save('lancet');
  for(let v=0;v<4;v++){
    create(512,1024);
    c.beginPath();c.moveTo(6,1024);c.lineTo(6,310);c.bezierCurveTo(6,145,149,80,256,5);c.bezierCurveTo(363,80,506,145,506,310);c.lineTo(506,1024);c.closePath();c.clip();
    box(0,0,512,1024,grad(0,0,0,1024,'#040515',['#112442','#2d1a35','#0f2f39','#171a27'][v],['#385a8e','#b47865','#4e9788','#6e7d9f'][v]));
    for(let j=0;j<900;j++)disk(rnd()*512,rnd()*830,rnd()*1.9,'#ffffefbe');
    for(let j=0;j<6;j++){
      let x=160+rnd()*190,y=156+rnd()*491;
      halo(x,y,98,'#8eceff62');star(x,y,4+rnd()*11,ivory);
    }
    for(let row=0;row<3;row++){
      for(let i=0;i<13;i++){
        let x=i*45-54,y=588+row*123+rnd()*180;
        let t=['#172036','#10152b','#070d1c'][row];
        box(x,y,54,1024,t);
        if(i%3==v%3){
          c.beginPath();c.moveTo(x-10,y);c.lineTo(x+25,y-155);c.lineTo(x+62,y);c.fillStyle=t;c.fill();
          line(x+25,y,x+25,y-206,t,3);star(x+25,y-198,3,metal)
        }
        for(let k=0;k<7;k++)if(rnd()<.58)box(x+12+(k%2)*20,y+10+Math.floor(k/2)*22,4,11,'#fac375bf');
      }
    }
    for(let x of [12,33,126,386,479,500]){line(x,0,x,1024,'#080d19',10);line(x-6,0,x-6,1024,metal,1)}
    for(let y of [133,754,865,980])line(0,y,512,y,'#0a111b',9);
    c.lineWidth=14;c.strokeStyle='#b7935d';c.beginPath();c.moveTo(6,1024);c.lineTo(6,310);c.bezierCurveTo(6,145,149,80,256,5);c.bezierCurveTo(363,80,506,145,506,310);c.lineTo(506,1024);c.stroke();
    save('vista'+v);
  }

  return out;
 },{verse,names,rooms});
 if(plaques){
   for(const r of rooms)fs.writeFileSync(path.join(process.argv[3],'poem'+r+'.png'),Buffer.from(images['poem'+r],'base64'));
   return;
 }
 for(const dir of ['items','models/item','textures/item'])fs.mkdirSync(path.join(root,dir),{recursive:true});
 for(const [key,encoded] of Object.entries(images)){
   if(process.argv[2]==='--cues'&&!key.startsWith('cue'))continue;
   if(process.argv[2]==='--twins'&&!key.startsWith('twins'))continue;
   const model='moonlight:item/'+key;
   const face={texture:'#art',uv:[0,0,16,16]};
   const asset={ambientocclusion:false,textures:{art:model,particle:model},elements:[{from:[0,0,7.99],to:[16,16,8.01],shade:false,light_emission:15,faces:{north:face,south:face}}]};
   fs.writeFileSync(path.join(root,'items',key+'.json'),JSON.stringify({model:{type:'minecraft:model',model}})+'\n');
   fs.writeFileSync(path.join(root,'models/item',key+'.json'),JSON.stringify(asset)+'\n');
   fs.writeFileSync(path.join(root,'textures/item',key+'.png'),Buffer.from(encoded,'base64'));
 }
 if(['--twins','--cues'].includes(process.argv[2]))return;
 function model(name,faces){
   let textures={};const elements=[];
   function cuboid(from,to,key,emission=0,angle=0){
    textures[key]='moonlight:item/'+key;
    let body={from,to,shade:true,light_emission:emission,faces:{}};
    if(angle)body.rotation={origin:[8,8,8],axis:'y',angle};
    for(let f of ['north','south','east','west','up','down'])body.faces[f]={texture:'#'+key,uv:[0,0,16,16]};
    elements.push(body);
   }
   faces(cuboid);
   textures.particle=Object.values(textures)[0];
   fs.writeFileSync(path.join(root,'items',name+'.json'),JSON.stringify({model:{type:'minecraft:model',model:'moonlight:item/'+name}})+'\n');
   fs.writeFileSync(path.join(root,'models/item',name+'.json'),JSON.stringify({textures,elements})+'\n');
 }
 for(let a of [0,1])model(a?'marble':'brass',add=>{
    let t=a?'silver':'gold';
    add([-.12,.01,-.12],[16.12,16.05,16.12],a?'ashcase':'case');
    for(let y of [.08,2.04,13.6,15.4])add([-.7,y,-.7],[16.7,y+.75,16.7],t);
    for(let x of [-.7,15.5])for(let z of [-.7,15.5])add([x,1,z],[x+1.2,15.5,z+1.2],t);
    for(let k of [0,45]){
      add([1,16.2,1],[15,16.85,15],t,0,k);
      add([2,16.85,2],[14,17.45,14],a?'ashcase':'case',0,k);
    }
 });
 model('handglass',add=>{
    for(let i=0;i<14;i++){
      let h=(14-i)*.52;
      add([8-h,1,i+1],[8+h,15,i+2],'opal4',13);
      for(let y of [1,14.55])add([8-h-.1,y,i+1],[8+h+.1,y+.46,i+2],'silver',12);
    }
 });
 model('handmirror',add=>{
    add([.75,.75,7.4],[15.25,15.25,8.6],'opal6',9);
    for(let n of [0,15]){
       add([0,n,7],[16,n+1,9],'gold',5);
       add([n,0,7],[n+1,16,9],'gold',5);
    }
 });
 model('cradle',add=>{
    // A pair of bronze pivots supporting the real rotating QFX mirror.
    for(let side of [-1,1]){
      let x=8+side*10;
      add([x-1,-3,7],[x+1,9,9],'gold');
      add([x-1.25,2,6.7],[x+1.25,6,9.3],'case');
      add([x-1.65,6.3,6.25],[x+1.65,9.7,9.75],'gold');
      add([x-1.9,7.15,7],[x+1.9,8.85,9],'opal7',12)
    }
    add([-3,-4,6.5],[19,-2.7,9.5],'gold');
    add([5,-6,5],[11,-3.8,11],'case');
 });
 model('pillar',add=>{
    add([6,0,6],[10,16,10],'case');
    for(let y of [0,2,13,15])add([5,y,5],[11,y+1,11],'gold')
 });
 for(let i=0;i<8;i++)model('lamp'+i,add=>{
    let t=i?'gold':'silver';
    for(let k of [0,45]){
      add([4,1.9,4],[12,14.1,12],'opal'+i,15,k);
      for(let y of [.8,13.8])add([3,y,3],[13,y+1.5,13],t,0,k);
    }
    for(let x of [3.2,11.8])for(let z of [3.2,11.8])add([x,1,z],[x+1,15,z+1],t);
    add([6,-1,6],[10,17,10],t);
 });
 console.log(Object.keys(images).length,'engravings');
}finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
