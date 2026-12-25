'use strict';
// In-memory only. The cache never writes plaintext or accepts an unvalidated
// ciphertext. Call commit only after a successful atomic settings write.
function create(protect){const cache=new Map();return {seed(k,value,encrypted){if(value&&encrypted)cache.set(k,{value,encrypted});},get(k,value){const old=cache.get(k);return old?.value===value?old.encrypted:protect(value);},commit(k,value,encrypted){if(value&&encrypted)cache.set(k,{value,encrypted});else cache.delete(k);}};}
module.exports={create};
