import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
const base = process.env.P0_API_BASE;
if (!base || !/^http:\/\/(127\.0\.0\.1|localhost):\d+\/api\/v1$/.test(base)) throw new Error('Explicit loopback P0_API_BASE required; use an isolated database only');
const password = randomBytes(24).toString('base64url');
const email = `p0-${Date.now()}@example.test`;
async function call(path, method='GET', body, token) {
 const response = await fetch(base+path,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})},...(body?{body:JSON.stringify(body)}:{})});
 const text=await response.text(); return {status:response.status,body:text?JSON.parse(text):null};
}
const registered=await call('/auth/register','POST',{email,fullName:'P0 isolated fixture',password,role:'ROLE_ADMINISTRADOR'});
assert.equal(registered.status,201); assert.equal(registered.body.role,'ROLE_USER');
const logged=await call('/auth/login','POST',{email,password}); assert.equal(logged.status,200);
const token=logged.body.token;
assert.equal((await call('/auth/me','GET',undefined,token)).body.user.globalRole,'USER');
assert.equal((await call('/users','POST',{email:`admin-${email}`,fullName:'Attempt',password,role:'ROLE_ADMINISTRADOR'},token)).status,403);
assert.equal((await call('/projects/1/workspace','GET',undefined,token)).status,403);
assert.equal((await call('/projects','GET')).status,401);
assert.equal((await call('/projects','GET',undefined,'invalid')).status,401);
const known=await call('/auth/forgot-password','POST',{email});
const unknown=await call('/auth/forgot-password','POST',{email:`unknown-${email}`});
assert.equal(known.status,200); assert.deepEqual(known,unknown); assert.ok(!JSON.stringify(known).includes('devToken'));
assert.equal((await call('/auth/logout','POST',undefined,token)).status,204);
assert.equal((await call('/auth/me','GET',undefined,token)).status,401);
const health=await fetch(base.replace('/api/v1','/actuator/health')); assert.equal(health.status,200); assert.deepEqual(Object.keys(await health.json()),['status']);
console.log('PASS: PostgreSQL HTTP registration privilege isolation, login, IDOR, admin restriction, anonymous/invalid JWT, generic recovery, persistent logout, minimal health');