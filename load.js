import http from 'k6/http';
import { check } from 'k6';
export const options = { vus: 6, duration: '15s', thresholds: {checks:['rate==1']} };
const base='http://127.0.0.1:18080/api';
const mode=__ENV.MODE || 'PESSIMISTIC';
export function setup() {
  const id=http.post(base+'/accounts').json('id');
  if(!id) throw Error('Cannot create account');
  return id;
}
export default function(id) {
  const res=http.post(base+'/transactions?mode='+mode,
    JSON.stringify({type:'DEPOSIT',amount:'0.01',destinationId:id}),
    {headers:{'Content-Type':'application/json','Idempotency-Key':id+'-'+__VU+'-'+__ITER}});
  check(res, {'deposit committed':r=>r.status===200});
}
