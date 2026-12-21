// Run with Node.js beside first-light.html. No dependencies or writes.
'use strict';
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const vm = require('node:vm');

const page = readFileSync(join(__dirname, 'first-light.html'), 'utf8');
const src = page.match(/<script id="optics">([\s\S]*?)<\/script>/);
assert(src, 'Missing optics script');
const {radices, starts, model, advance, actions} = vm.runInNewContext(
  src[1] + '\n;({radices,starts,model,advance,actions})', {}, {timeout:1000}
);
// Room 02 stores (restored channels, current lamp). Rooms 09/11 require a final interaction.
const expected = [
  [2], [7,0], [1,1,2,0], [1,3], [0,0,1,1], [3,0,2], [0,1,2,1], [4,1,3],
  [2,4,0,3,1,1], [1,1,0,1,0,0,0], [0,0,1,0,2,3,1]
];
assert.equal(radices.length, expected.length);
let total = 0;
const results = [];
for (const [room, dims] of radices.entries()) {
  const queue = [[starts[room],0]];
  const seen = new Set([starts[room].join(',')]);
  const solved = [];
  let maxSegments = 0, minimum = Infinity;
  // Search only arrangements reachable through the same controls as the player.
  for (let j=0; j<queue.length;j++){
    const [s,d] = queue[j];
    const m = model(room,s);
    if(m.rays) maxSegments=Math.max(maxSegments,m.rays.reduce((n,r)=>n+r.points.length-1,0));
    if(m.win){
      minimum = Math.min(minimum,d);
      solved.push(Array.from(s));
      continue;
    }
    let enabled=0;
    for(let k=0;k<actions(room);k++) for(const delta of [-1,1]){
      const z = advance(room,s,k,delta);
      assert.equal(z.length,dims.length);
      const key=z.join(',');
      if (key!==s.join(','))enabled++;
      if(seen.has(key))continue;
      seen.add(key);
      queue.push([z,d+1]);
    }
    assert(enabled>0,'Stuck in room '+(room+1));
  }
  assert.deepEqual(solved,[expected[room]],'Unexpected solutions in room '+(room+1));
  assert.equal(model(room,starts[room]).win,false);
  if(room===9) {
    assert.equal(maxSegments,14);
    const {rays} = model(room,expected[room]);
    assert.deepEqual(Array.from(rays,r=>Array.from(r.used,k=>k+1)),[[1,2,3],[4,6,5],[7,3]]);
  }
  total+=seen.size;
  results.push({room:room+1, reachable:seen.size, solutions:solved.length, minimum,...(maxSegments?{maxSegments}:{})});
}
// All six orders of the RGB switches must work. Neither an empty click nor a double click counts.
for(const order of ['012','021','102','120','201','210']){
  let s=starts[1],mask=0;
  assert.deepEqual(Array.from(advance(1,s,3)),[0,0]);
  for(const v of order){
    const k=Number(v);
    s=advance(1,s,k);
    assert.equal(model(1,s).active,true);
    assert.equal(s[0],mask);
    mask|=1<<k;
    s=advance(1,s,3);
    assert.deepEqual(Array.from(s),[mask,0]);
    assert.deepEqual(Array.from(advance(1,s,3)),[mask,0]);
    assert.deepEqual(Array.from(advance(1,s,k)),[mask,0]);
  }
  assert.equal(model(1,s).win,true);
}
assert.equal(model(2,[0,1,2,0]).win,false);
assert.equal(model(3,[0,3]).win,false);
assert.equal(model(4,[0,0,1,0]).win,false);
for (const r of [8,10]) {
  const before=expected[r].slice();before[before.length-1]=0;
  assert.equal(model(r,before).win,false);
  assert.equal(model(r,before).active,true);
  assert.deepEqual(Array.from(advance(r,starts[r],before.length-1)),Array.from(starts[r]));
}
console.table(results);
console.log('Checked '+total+' reachable states, '+results.length+' unique solutions and six RGB orders.');
