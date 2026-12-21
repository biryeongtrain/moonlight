// Redirect stdout to reference.txt or use --edges for the transition digest.
'use strict';
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const vm = require('node:vm');

const page = readFileSync(join(__dirname, '../docs/design/first-light.html'), 'utf8');
const src = page.match(/<script id="optics">([\s\S]*?)<\/script>/);
assert(src, 'Missing optics script');
const {radices, starts, model, advance, actions} = vm.runInNewContext(
  src[1] + '\n;({radices,starts,model,advance,actions})', {}, {timeout:1000}
);
const edges=process.argv.includes('--edges');
const hash=require('node:crypto').createHash('sha256');
let count=0;
// Recompute the reachable domain from the standalone design, without Java.
for (let r=0;r<11;r++) {
    const queue=[starts[r]], seen=new Set([starts[r].join('')]);
    for (const s of queue) {
        const m=model(r,s);
        const data=[m.trays,m.valid?.map(Number),m.mix,m.rows,m.side&&Array.from(m.side).sort(),m.diag&&Array.from(m.diag).sort(),m.rays?.map(a=>Number(a.ok)),m.tiles].filter(Boolean);
        if(r===2)data.push(m.received);
        if(!edges)console.log([r+1,s.join(''),+m.win,+!!m.active,+!!m.split,+!!m.visible,data.flat().join('')||'-'].join(' '));
        for(let k=0;k<actions(r);k++) for(const direction of [-1,1]) {
            const z=advance(r,s,k,direction),key=z.join('');
            hash.update([r+1,s.join(''),k,direction,key].join(' ')+'\n');count++;
            if(!seen.has(key)){seen.add(key);queue.push(z)}
        }
    }
}
if(edges)console.log(count,hash.digest('hex'));
