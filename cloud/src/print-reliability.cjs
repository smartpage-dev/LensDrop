'use strict';
// Reconciliation is deliberately observational: never infer physical paper output from queue state.
const {requireValue:need}=require('./store.cjs');
const UNCERTAIN=new Set(['submitting','submitted_unconfirmed','outcome_unknown']);
const ACTIVE=new Set(['awaiting_file','receiving','ready']);
function classify(state){return UNCERTAIN.has(state)?'OPERATOR_REVIEW_PAPER':ACTIVE.has(state)?'IN_PROGRESS':state==='operator_confirmed'?'OPERATOR_CONFIRMED':state==='failed_before_submit'?'SAFE_MANUAL_DECISION':'CLOSED_OR_ATTENTION';}
function describe(s,eventId){need(s.one('SELECT id FROM events WHERE id=?',eventId),404,'event_not_found');
 const stations=s.all('SELECT id,label,last_seen,paused,revoked,queue_mode FROM print_stations WHERE event_id=? ORDER BY label',eventId);
 const history=s.all(`SELECT j.id,j.station_id,j.device_id,j.state,j.updated,j.created,j.report_revision,
  l.photo_id FROM print_jobs j LEFT JOIN print_photo_links l ON l.job_id=j.id WHERE j.event_id=? ORDER BY j.created DESC LIMIT 100`,eventId);
 const counts=Object.create(null);for(const row of s.all('SELECT state,count(*) n FROM print_jobs WHERE event_id=? GROUP BY state',eventId))counts[row.state]=row.n;
 const now=Date.now();return {event_id:eventId,generated_at:now,
  print_route:require('./event-workflow.cjs').settings(s,eventId).print_route,
  stations:stations.map(x=>({...x,paused:!!x.paused,revoked:!!x.revoked,online_recently:!!x.last_seen&&now-x.last_seen<90000})),
  queue:counts,operator_attention:history.filter(x=>UNCERTAIN.has(x.state)),
  jobs:history.map(({id,station_id,device_id,state,updated,created,report_revision,photo_id})=>({id,station_id,device_id,state,updated,created,report_revision,photo_id:photo_id||null,action:classify(state)})),
  warning:'Submitting or uncertain means inspect the physical print and station ledger. Never create another job ID to retry. Cloud receipts cannot prove paper output.'};}
module.exports={describe,classify,UNCERTAIN};
