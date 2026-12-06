'use strict';
const $=id=>document.getElementById(id);
const base='https://htraffuxxyoqsexxypwh.supabase.co',key='sb_publishable_HoyZcqGGPcjM8nd5P1J74g_9AatBXP6';
let session=null;
const status=t=>{$('status').textContent=t};
function save(s){session=s;try{if(s)sessionStorage.setItem('champ.account',JSON.stringify(s));else sessionStorage.removeItem('champ.account')}catch{}}
async function request(path,{method='GET',body,auth=true}={}){const headers={apikey:key,'Content-Type':'application/json'};if(auth&&session?.access_token)headers.Authorization='Bearer '+session.access_token;const res=await fetch(base+path,{method,headers,...(body===undefined?{}:{body:JSON.stringify(body)})});if(!res.ok){const e=await res.json().catch(()=>({}));throw new Error(e.msg||e.message||'Request failed ('+res.status+')')}return res}
async function show(){const signed=!!session;$('login').hidden=signed;$('dashboard').hidden=!signed;$('title').textContent=signed?'Your account.':'Welcome back.';$('download').hidden=true;$('pairing').hidden=true;if(!signed)return;$('who').textContent=session.user?.email||'';const rights=await(await request('/rest/v1/champ_entitlements?select=granted_at')).json();$('redeem').hidden=rights.length>0;$('pairing').hidden=!rights.length;$('access').textContent=rights.length?'License active. Checking release availability…':'No active license. Enter your key below.';if(rights.length){const files=await(await request('/storage/v1/object/list/champ-releases',{method:'POST',body:{prefix:'',search:'champ-client.jar'}})).json();const ready=files.some(x=>x.name==='champ-client.jar');$('download').hidden=!ready;$('access').textContent=ready?'License active. Your download is ready.':'License active. No release has been uploaded yet.'}}
async function busy(button,fn){button.disabled=true;status('');try{await fn()}catch(e){status(e.message||'Something went wrong.')}finally{button.disabled=false}}
async function login(signup){if(!$('login').reportValidity())return;const button=signup?$('signup'):$('login').querySelector('[type=submit]');await busy(button,async()=>{const result=await(await request(signup?'/auth/v1/signup':'/auth/v1/token?grant_type=password',{method:'POST',body:{email:$('email').value.trim(),password:$('password').value},auth:false})).json();$('password').value='';if(result.access_token){save(result);await show()}else status('Check your email to confirm your account, then log in.')})}
$('login').addEventListener('submit',e=>{e.preventDefault();login(false)});$('signup').onclick=()=>login(true);
$('redeem').addEventListener('submit',e=>{e.preventDefault();busy(e.currentTarget.querySelector('button'),async()=>{const p_key=$('license').value.trim();const result=await(await request('/rest/v1/rpc/champ_redeem_license',{method:'POST',body:{p_key}})).json();$('license').value='';if(result==='redeemed'||result==='already_owned'){await show();status('License active.')}else status(result==='rate_limited'?'Too many attempts. Try again in 15 minutes.':'Invalid, expired or previously used license.')})});
$('logout').onclick=()=>busy($('logout'),async()=>{try{await request('/auth/v1/logout',{method:'POST'})}finally{save(null);await show()}});
$('download').onclick=()=>busy($('download'),async()=>{const response=await request('/storage/v1/object/authenticated/champ-releases/champ-client.jar');const url=URL.createObjectURL(await response.blob());const a=document.createElement('a');a.href=url;a.download='champ-client.jar';a.click();setTimeout(()=>URL.revokeObjectURL(url),30000)});
(async()=>{try{document.documentElement.dataset.theme=localStorage.getItem('champ-theme')||'dark';const s=JSON.parse(sessionStorage.getItem('champ.account'));if(s?.access_token){if(s.expires_at>Date.now()/1000+60)save(s);else if(s.refresh_token){const fresh=await(await request('/auth/v1/token?grant_type=refresh_token',{method:'POST',body:{refresh_token:s.refresh_token},auth:false})).json();save(fresh)}}await show()}catch(e){save(null);await show();status('Please sign in again.')}})();

$('pair').onclick = () => busy($('pair'), async () => {
  const response = await request('/rest/v1/rpc/champ_pair_client', {method:'POST', body:{}});
  const token = await response.json();
  if (!/^[0-9a-f]{64}$/.test(token)) throw new Error('Invalid pairing response.');
  const url = URL.createObjectURL(new Blob([token + '\n'], {type:'text/plain'}));
  const link = document.createElement('a');
  link.href = url;
  link.download = 'champ-device.txt';
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 30000);
  status('Pairing file created. Keep it private and install it before launching Champ.');
});
