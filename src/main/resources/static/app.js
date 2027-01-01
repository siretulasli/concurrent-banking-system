const el=id=>document.getElementById(id);
const money=n=>Number(n).toLocaleString('tr-TR',{style:'currency',currency:'TRY'});
const uuid=()=>crypto.randomUUID();
let ids=[], storage, pending;
async function api(path,body,key){
  const options=body===undefined?{}:{method:'POST',headers:{'Content-Type':'application/json','Idempotency-Key':key||uuid()},body:JSON.stringify(body)};
  const r=await fetch('/api/'+path,options);
  const data=await r.json();
  if(!r.ok) throw Object.assign(new Error(data.detail||data.error||'İstek reddedildi'),{status:r.status});
  return data;
}
function action(fn){
  return async event=>{
    event?.preventDefault();
    const inputs=[...document.querySelectorAll('button,select,input')];
    inputs.forEach(x=>x.disabled=true);
    el('message').textContent='';
    try{await fn()}catch(e){el('message').textContent=e.message}
    finally{inputs.forEach(x=>x.disabled=false)}
  };
}
function options(id){
  el('account').replaceChildren(...ids.map(n=>new Option('Hesap #'+n,n,false,n===id)));
  el('to').replaceChildren(...ids.filter(n=>n!==id).map(n=>new Option('Hesap #'+n,n)));
}
async function refresh(){
  const id=Number(el('account').value);
  el('history').replaceChildren();
  el('balance').textContent='—';
  if(!id){el('history').textContent='Başlamak için bir hesap aç veya deneyi çalıştır.';return}
  const a=await api('accounts/'+id);
  el('balance').textContent=money(a.balance);
  const list=await api('accounts/'+id+'/transactions');
  if(!list.length) el('history').textContent='Henüz işlem yok.';
  for(const m of list){
    const entry=document.createElement('article');
    const label={TRANSFER:'Transfer #'+m.sourceId+' → #'+m.destinationId,DEPOSIT:'Para yatırma',WITHDRAWAL:'Para çekme'}[m.type];
    entry.textContent=label+' · '+(m.sourceId===id?'−':'+')+money(m.amount);
    entry.append(document.createElement('br'));
    const time=document.createElement('small');
    time.textContent='#'+m.id+' · '+new Date(m.createdAt).toLocaleString('tr-TR');
    entry.append(time);
    el('history').append(entry);
  }
}
async function openAccount(){
  const {id}=await api('accounts',{});
  ids=[id,...ids.filter(n=>n!==id)];
  localStorage.setItem(storage,JSON.stringify(ids));
  options(id);
  await refresh();
  return id;
}
const post=(body,key)=>api('transactions?mode='+el('strategy').value,body,key);
el('create').onclick=action(openAccount);
el('account').onchange=action(async()=>{options(Number(el('account').value));await refresh()});
el('type').onchange=()=>el('dest').hidden=el('type').value!=='TRANSFER';
el('refresh').onclick=action(refresh);
el('payment').onsubmit=action(async()=>{
  const id=Number(el('account').value),type=el('type').value;
  if(!id) throw Error('Önce hesap aç.');
  if(type==='TRANSFER'&&!el('to').value) throw Error('Transfer için ikinci bir hesap aç.');
  const body={type,amount:el('amount').value,sourceId:type==='DEPOSIT'?null:id,
    destinationId:type==='DEPOSIT'?id:type==='TRANSFER'?Number(el('to').value):null};
  const signature=JSON.stringify(body);
  if(pending?.signature!==signature) pending={key:uuid(),signature};
  try{await post(body,pending.key);pending=null;el('amount').value=''}
  finally{await refresh()}
});
el('race').onclick=action(async()=>{
  el('result').textContent='';
  const id=await openAccount();
  await post({type:'DEPOSIT',amount:1000,destinationId:id});
  const start=performance.now(), amounts=[800,500,300];
  const responses=await Promise.allSettled(amounts.map(amount=>post({type:'WITHDRAWAL',amount,sourceId:id})));
  const ms=Math.round(performance.now()-start);
  const accepted=amounts.filter((_,i)=>responses[i].status==='fulfilled');
  const success=responses.every(r=>r.status==='fulfilled'||(r.reason.status===409&&r.reason.message==='Yetersiz bakiye'));
  const {balance}=await api('accounts/'+id);
  const records=await api('accounts/'+id+'/transactions');
  const ok=success&&balance===200&&accepted.reduce((s,n)=>s+n,0)===800&&records.length===accepted.length+1
    &&responses.every(r=>r.status==='rejected'||records.some(m=>m.id===r.value.id));
  el('result').textContent=(ok?'Tutarlı':'İncele')+' · Kalan '+money(balance)+' · '+ms+' ms';
  const detail=document.createElement('div');
  detail.textContent=amounts.map((a,i)=>a+' TL '+(accepted.includes(a)?'✓':responses[i].reason.message)).join(' · ');
  el('result').append(detail);
  await refresh();
});
action(async()=>{
  const mode=(await api('mode')).storage;
  storage='banking-accounts-'+mode;
  el('mode').textContent=mode==='demo'?'Demo · Geçici bellek':'PostgreSQL';
  el('strategy').hidden=mode==='demo';
  ids=mode==='demo'?[]:JSON.parse(localStorage.getItem(storage)||'[]');
  options(ids[0]);
  await refresh();
})();
