'use strict';
const $=s=>document.querySelector(s);
const categories=['All','Combat','Movement','Visuals','World','Utility','Internals'];
const modules=[...window.CHAMP_MODULES].sort((a,b)=>a.name.localeCompare(b.name));
let active='All';
const counts=Object.fromEntries(categories.map(c=>[c,c==='All'?modules.length:modules.filter(m=>m.category===c).length]));
function render(){
 const query=$('#search').value.trim().toLowerCase();
 const found=modules.filter(m=>(active==='All'||m.category===active)&&m.name.toLowerCase().includes(query));
 const grid=$('#module-grid');grid.replaceChildren();
 for(const m of found){const card=document.createElement('article');card.className='module';const name=document.createElement('b');name.textContent=m.name;const meta=document.createElement('small');const dot=document.createElement('span');dot.className='dot';meta.append(dot,document.createTextNode(m.category));card.append(name,meta);grid.append(card)}
 $('#result-count').textContent=found.length+' of '+modules.length+' modules';
 $('#no-results').hidden=found.length!==0;
 document.querySelectorAll('.filter').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.category===active)));
}
for(const c of categories){const b=document.createElement('button');b.type='button';b.className='filter';b.dataset.category=c;b.textContent=c;const count=document.createElement('small');count.textContent=counts[c];b.append(count);b.addEventListener('click',()=>{active=c;render()});$('#filters').append(b)}
$('#search').addEventListener('input',render);render();
$('#visual-jump').addEventListener('click',()=>{active='Visuals';$('#search').value='';render();$('#modules').scrollIntoView()});
$('#theme').addEventListener('click',()=>{const t=document.documentElement.dataset.theme==='dark'?'light':'dark';document.documentElement.dataset.theme=t;try{localStorage.setItem('champ-theme',t)}catch(e){}});
const menu=$('#menu'),links=$('#links');function closeMenu(){links.classList.remove('open');menu.setAttribute('aria-expanded','false')}menu.addEventListener('click',()=>{const open=links.classList.toggle('open');menu.setAttribute('aria-expanded',String(open))});links.querySelectorAll('a').forEach(a=>a.addEventListener('click',closeMenu));
const dialog=$('#info-dialog');document.querySelectorAll('[data-dialog]').forEach(b=>b.addEventListener('click',()=>{$('#dialog-title').textContent=b.dataset.dialog==='account'?'Account access':'Champ access';$('#dialog-text').textContent=b.dataset.dialog==='account'?'Account services are not connected yet. No credentials are collected by this website.':'Official pricing and checkout are not configured yet.';dialog.showModal()}));$('.close').addEventListener('click',()=>dialog.close());
const intro=$('#intro');function endIntro(){intro.hidden=true;try{sessionStorage.setItem('champ-intro','1')}catch(e){}}try{if(!location.hash&&!sessionStorage.getItem('champ-intro')&&!matchMedia('(prefers-reduced-motion: reduce)').matches){intro.hidden=false;setTimeout(endIntro,1400)}}catch(e){}$('#skip-intro').addEventListener('click',endIntro);document.addEventListener('keydown',e=>{if(e.key==='Escape'&&!intro.hidden)endIntro()});
function scrollProgress(){const h=document.documentElement.scrollHeight-innerHeight;$('.progress').style.width=(h>0?Math.min(100,Math.max(0,scrollY/h*100)):0)+'%'}addEventListener('scroll',scrollProgress,{passive:true});addEventListener('resize',scrollProgress);scrollProgress();$('#year').textContent=new Date().getFullYear();
