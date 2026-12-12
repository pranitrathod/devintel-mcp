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
  const named=/\b(documents|gateway_samples|chunks|ingestion_outbox|ingestion_dead_letters)\b/.test(question);
  return (named||/\btables?\b/.test(question)) &&
    /\b(data|rows?|records?|contents?|values|entries|select|display|preview|show|list|fetch|give me|what is in|what's in|how many|count)\b/.test(question);
}
