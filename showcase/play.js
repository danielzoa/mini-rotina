'use strict';
const $=s=>document.querySelector(s);
const cast=[
 ['Pingo','pingo','O dragão que coleciona estrelas e adora uma história antes de dormir.'],
 ['Dragão lilás','pet_lilac','Suas asas cor-de-rosa fazem vento nas páginas do livro. É hora de ler!'],
 ['Tigrinho','pet_tiger','Gosta de contar as listras no espelho enquanto escova os dentes.'],
 ['Leãozinho','pet_lion','Guarda os brinquedos por tamanho. O menor sempre se esconde na juba.'],
 ['Lobinho azul','pet_blue_wolf','Ouve a lua chegar e escolhe um cantinho para descansar.'],
 ['Lobinho caramelo','pet_caramel_wolf','Arruma a mochila com você e nunca esquece o lanche.']
];
const poses=['','_affection','_sad','_sleep'];
const labels=['Feliz','Carinho','Triste','Soninho'];
const replies=['Toque no pet para fazer carinho.','Que carinho gostoso!','Tudo bem ficar triste. Quer um abraço?','Psiu… hora de descansar.'];
let pet=0, mood=0, restore;
const art=(i,m)=>cast[i][1]+poses[m]+'.webp';
function choice(group,label,fn,pic){
 const b=document.createElement('button');
 if(pic){const img=new Image();img.src=pic;img.alt='';b.append(img)}
 b.append(label);b.onclick=fn;$(group).append(b);
}
function pose(n){
 clearTimeout(restore);
 $('#portrait').src=art(pet,n);
 $('#portrait').alt=cast[pet][0]+', '+labels[n];
 $('#response').textContent=replies[n];
 [...$('#moods').children].forEach((b,i)=>b.setAttribute('aria-pressed',i===n));
}
function select(i){
 pet=i;
 [...$('#pets').children].forEach((b,j)=>b.setAttribute('aria-pressed',j===i));
 $('#name').textContent=cast[i][0];$('#story').textContent=cast[i][2];
 $('#go').textContent='Brincar com '+cast[i][0];pose(mood=0);
}
cast.forEach(([name],i)=>choice('#pets',name,()=>select(i),art(i,0)));
labels.forEach((name,i)=>choice('#moods',name,()=>pose(mood=i)));
$('#hug').onclick=()=>{pose(1);restore=setTimeout(()=>pose(mood),2000)};
select(0);
const modal=$('dialog'), next=$('#next'),skip=$('#skip');
const steps=['Escovar os dentes','Ler uma história','Hora de dormir'];
let phase,index,ms,deadline,interval;
function paint(){
 $('#time').textContent='00:'+String(Math.ceil(ms/1000)).padStart(2,'0');
 $('#ring').style.setProperty('--pct',ms/100+'%');
}
function finish(){
 clearInterval(interval);phase='done';ms=0;paint();
 $('#friend').src=art(pet,index===2?3:1);
 $('#hint').textContent=index===2?'Boa noite! Você concluiu a rotina.':'Uma estrela para você! ★';
 next.textContent=index===2?'Terminar':'Próxima tarefa →';skip.hidden=true;
}
function tick(){
 ms=Math.max(0,deadline-performance.now());paint();
 if(!ms){clearInterval(interval);phase='confirm';next.textContent='Concluir';skip.hidden=true;$('#hint').textContent='Tudo pronto? Confirme para continuar.'}
}
function run(){
 clearInterval(interval);phase='running';deadline=performance.now()+ms;
 next.textContent='Pausar';$('#hint').textContent='Cada tarefa dura 10 segundos nesta prévia.';
 interval=setInterval(tick,100);paint();
}
function start(i){
 index=i;ms=10000;skip.hidden=false;
 modal.classList.toggle('night',i===2);
 $('#task').textContent=steps[i];$('#stage').textContent=cast[pet][0]+' • '+(i+1)+' de 3';
 $('#friend').src=art(pet,i===2?3:0);run();
}
next.onclick=()=>{
 if(phase==='running'){tick();if(phase==='confirm')return;clearInterval(interval);phase='paused';next.textContent='Continuar';$('#hint').textContent='Tudo bem fazer uma pausa.'}
 else if(phase==='paused')run();
 else if(phase==='confirm')finish();
 else if(index===2)modal.close();else start(index+1);
};
skip.onclick=finish;
modal.onclose=()=>clearInterval(interval);
document.querySelectorAll('[data-play]').forEach(b=>b.onclick=()=>{start(0);modal.showModal()});
let closed=[];
window.onbeforeprint=()=>{closed=[...document.querySelectorAll('details:not([open])')];closed.forEach(d=>d.open=true)};
window.onafterprint=()=>closed.forEach(d=>d.open=false);
$('#print').onclick=()=>window.print();
