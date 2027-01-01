import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
const base='http://127.0.0.1:'+(process.env.BANK_HTTP_PORT||8080);
async function call(path,body,key=randomUUID()){
  const r=await fetch(base+'/api/'+path,body?{method:'POST',headers:{'Content-Type':'application/json','Idempotency-Key':key},body:JSON.stringify(body)}:{});
  const data=await r.json();
  if(r.status>=500) throw Error(JSON.stringify(data));
  return {status:r.status,...data};
}
assert.equal((await fetch(base+'/')).status,200);
const demo=(await call('mode')).storage==='demo';
const open=async()=>{const a=await call('accounts',{});assert.equal(a.balance,0);return a.id};
const balance=async id=>(await call('accounts/'+id)).balance;
const history=async id=>(await (await fetch(base+'/api/accounts/'+id+'/transactions')).json());
for(const mode of demo?['PESSIMISTIC']:['PESSIMISTIC','OPTIMISTIC']){
  const post=(type,sourceId,destinationId,amount,key)=>call('transactions?mode='+mode,{type,sourceId,destinationId,amount},key);
  const a=await open(), b=await open(), key=randomUUID();
  const deposits=await Promise.all(Array.from({length:8},()=>post('DEPOSIT',null,a,1000,key)));
  assert.ok(deposits.every(x=>x.status===200&&x.id===deposits[0].id));
  assert.equal(await balance(a),1000);
  assert.equal((await post('DEPOSIT',null,a,999,key)).status,409);
  for(const n of [0,-1,0.001])assert.equal((await post('DEPOSIT',null,a,n)).status,400);
  assert.equal((await post('TRANSFER',a,a,1)).status,400);
  const start=performance.now();
  const race=await Promise.all([800,500,300].map(n=>post('WITHDRAWAL',a,null,n)));
  assert.ok(race.every(r=>[409,200].includes(r.status)));
  assert.equal(await balance(a),200);
  assert.equal((await history(a)).length,1+race.filter(r=>r.status===200).length);
  console.log(demo?'DEMO':mode,race.map(r=>r.status),Math.round(performance.now()-start),'ms incl. reads');
  assert.equal((await post('TRANSFER',a,b,250)).status,409);
  assert.equal((await history(b)).length,0);
  assert.equal((await post('TRANSFER',a,b,100)).status,200);
  const paired=await Promise.all(Array.from({length:12},(_,i)=>post('TRANSFER',i%2?a:b,i%2?b:a,'0.01')));
  assert.ok(paired.every(x=>x.status===200));
  assert.equal(await balance(a),100);
  assert.equal(await balance(b),100);
  const c=await open();
  assert.equal((await post('DEPOSIT',null,c,'99999999999999999.99')).status,200);
  assert.equal((await post('TRANSFER',a,c,1)).status,409);
  assert.equal(await balance(a),100);
  assert.equal((await history(c)).length,1);
  console.log('PASS: duplicate keys, validation, race, opposite transfers, rollback');
}
