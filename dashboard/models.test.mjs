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

import {searchCode,condition,services} from './src/models.ts';
const graph={units:[{name:'Api',path:'Api.java',routes:[{mapping:'GET /a',method:'read'},{mapping:'POST /a',method:'save'}]}],
evidence:[{owner:'Api',method:'read',path:'Api.java',invokes:['Db.query'],calls:[],data:[]},
{owner:'Api',method:'save',path:'Api.java',invokes:[],calls:[],data:[{target:'outbox'}]},
{owner:'Db',method:'query',path:'Db.java',invokes:['Api.read'],calls:[],data:[{target:'orders'}]}]};
test('question search keeps reads separate from writes and terminates cycles',()=>{
 assert.deepEqual(searchCode(graph,'Which table does GET /a use?').map(x=>x.fact.method),['read','query']);
 assert.deepEqual(searchCode(graph,'Trace POST /a').map(x=>x.fact.method),['save']);
 assert.deepEqual(searchCode(graph,'GET /missing'),[]);
 assert.equal(searchCode(graph,'Explain Api.java').length,3);
});
test('replay distinguishes healthy, degraded, failing and recovery',()=>{
 assert.deepEqual(services.map(s=>condition(s.series[12])),['Failing','Degraded','Degraded','Healthy']);
 assert.ok(services.every(s=>condition(s.series[0])==='Healthy'&&condition(s.series[13])==='Healthy'));
 assert.equal(services[0].series[12].rps/services[0].series[0].rps,12);
});

import {isTableQuestion} from './src/table-question.ts';
test('routes row prompts separately from code and runbook questions',()=>{
  for(const q of ['What are the data in xyz table?', 'Show 5 rows from gateway_samples', 'Preview documents','What data is in the chunks table?'])
    assert.ok(isTableQuestion(q), q);
  for(const q of ['Which tables does POST /api/knowledge/documents use?','Explain KnowledgeServiceImpl','What causes a database timeout?'])
    assert.equal(isTableQuestion(q),false,q);
});
test('distinguishes measured analytics, metadata, joins and code',()=>{
 for(const q of ['Which service experienced the highest failure rate between 8 AM and 10 AM?',
   'Count documents by status','Show chunks per document','Show columns in orders table','List connected tables','Show traffic by route in the last 15 minutes'])
   assert.ok(isTableQuestion(q),q);
 assert.equal(isTableQuestion('Explain RequestMetricsFilter.java'),false);
});
