import test from 'node:test';
import assert from 'node:assert/strict';
import {impact,layout} from './src/models.ts';
test('impact includes indirect callers, excludes selected type in cycles',()=>{
 const units=[{name:'Controller',dependencies:['Service']},{name:'Service',dependencies:['Repo']},{name:'Repo',dependencies:['Service']},{name:'Other',dependencies:[]}];
 assert.deepEqual(impact(units,units[2]).map(x=>x.name),['Controller','Service']);
});
test('topology preserves disconnected observations and only highlights exposed paths',()=>{
 const result=layout({links:[{caller:'gateway',target:'orders'},{caller:'orders',target:'cache'}],exposed:['gateway','orders'],investigation:{observedServices:['batch']}});
 assert.equal(result.nodes.length,4);
 assert.deepEqual(result.edges.map(e=>e.hot),[true,false]);
 assert.ok(result.nodes.every(n=>Number.isFinite(n.x+n.y)));
});
