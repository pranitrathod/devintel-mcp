export interface TableAnswer {
  table:string;
  source:string;
  readAt:string;
  rows:Record<string,string|number|null>[];
  hasMore:boolean;
  message:string;
}

// Preserve API lineage questions such as "Which tables does POST /api/... use?"
export function isTableQuestion(input:string){
  const question=input.trim().toLowerCase();
  if(question.includes('/api/')||/\b(which tables? does|trace|explain|where is|what does)\b/.test(question))return false;
  const metric=/\b(failures?|errors?|5xx|latency|slowest|traffic|requests?|response time)\b/.test(question);
  if(metric&&/\b(which|rank|how many|show|compare|highest|average|slowest|last|past|between|today|yesterday|total)\b/.test(question))return true;
  if(/\b(chunks (per|by|for each) document|documents (grouped )?by status|connected tables)\b/.test(question))return true;
  const named=/\b(documents|gateway_samples|chunks|ingestion_outbox|ingestion_dead_letters)\b/.test(question);
  return (named||/\btables?\b/.test(question)) &&
    /\b(data|rows?|records?|contents?|values|entries|columns|read|select|display|preview|show|list|fetch|give me|what is in|what's in|how many|count)\b/.test(question);
}
