// Run only against the isolated Phase 4B Compose project. No personal data or provider keys.
const fs=require('node:fs'), crypto=require('node:crypto'), {execFileSync}=require('node:child_process');
const newman=require('newman');
const container='shop-p4b-33b1ee2-mysql-1';
const stack='shop-p4b-33b1ee2-app-1';
function docker(...args){return execFileSync('docker',args,{encoding:'utf8'}).trim()}
if (!docker('port',stack,'18091/tcp').split('\n').includes('127.0.0.1:18149')) throw Error('Wrong disposable port');
if (docker('exec',stack,'printenv','SHOP_MAIL')!=='false') throw Error('Mail must be disabled');
const seed=crypto.randomBytes(5).toString('hex'), secret=()=>crypto.randomBytes(18).toString('hex');
const buyer='b'+seed,seller='s'+seed,admin='a'+seed,password=secret();
const reset=crypto.randomBytes(32).toString('base64url'), verify=crypto.randomBytes(32).toString('base64url');
const data=JSON.parse(fs.readFileSync('postman/Shop.postman_collection.json'));
const templates=data.item.flatMap(x=>x.item), coverage=new Set();
const vars={baseUrl:'http://127.0.0.1:18149',quantity:1,operation:'add',checkoutKey:'first'+seed,returnKey:'return'+seed,
 paymentMethod:'COD',keyword:'Notebook',email:buyer+'@example.org',signature:'invalid',
 collectionReceipt:'TSTC'+seed.toUpperCase(),refundReceipt:'TSTR'+seed.toUpperCase(),collectionAmount:161.99,refundAmount:161.99};
let items=[],total=0,requests=0,assertions=0,failed=0,failures=0;
function add(i,status=200,extra=[],values={}){
 const t=structuredClone(templates[i]);
 coverage.add(i);
 t.name=i+' '+t.name;
 function replace(s){
  for(const [k,v] of Object.entries(values)) s=s.replaceAll('{{'+k+'}}',String(v));
  return s.replaceAll('SAVE10','S'+seed.toUpperCase()).replaceAll('Stationery','Stationery'+seed);
 }
 t.request.url=replace(t.request.url);
 for(const h of t.request.header) h.value=replace(h.value);
 if(t.request.body?.raw)t.request.body.raw=replace(t.request.body.raw);
 if(i===23)t.request.body.formdata[0].src='target/phase3/fixture.png';
 t.event??=[];
 if(status>=400)t.event=t.event.filter(x=>x.listen!=='test');
 t.event.push({listen:'test',script:{type:'text/javascript',exec:[
  "pm.test('HTTP "+status+"',()=>pm.response.to.have.status("+status+"));",...extra
 ]}});
 items.push(t);
}
const capture=(key,expr=key)=>["pm.environment.set('"+key+"',pm.response.json()."+expr+");"];
const login=who=>add(2,200,[],{username:who,'vault:shop-password':password});
const db=sql=>execFileSync('docker',['exec','-i',container,'bash','-c','MYSQL_PWD="$MYSQL_PASSWORD" mysql -ushop_it -D shop_app'],{input:sql});
async function batch(){
 const collection={info:data.info,item:items};
 total+=items.length;
 items=[];
 const s=await new Promise((resolve,reject)=>newman.run({collection,environment:{values:Object.entries(vars).map(([key,value])=>({key,value:String(value),enabled:true}))}},(err,result)=>err?reject(err):resolve(result)));
 const stats=s.run.stats;
 requests+=stats.requests.total;
 assertions+=stats.assertions.total;
 failed+=stats.assertions.failed;
 failures+=s.run.failures.length;
 for(const f of s.run.failures)console.log(f.source?.name,f.error.name,f.error.name==='AssertionError'?f.error.message.slice(0,95):'script failure');
}
(async()=>{
 fs.writeFileSync('target/phase3/fixture.png',Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jR1cAAAAASUVORK5CYII=','base64'));
 add(0);
 for(const username of [buyer,seller,admin])add(1,200,[],{username,email:username+'@example.org','vault:shop-password':password});
 await batch();
 if(failures)throw Error('Signup failed');
 for(const [who,role] of [[admin,'ROLE_ADMIN'],[seller,'ROLE_SELLER']])
  db("INSERT INTO user_role(user_id,role_id) SELECT u.user_id,r.role_id FROM users u CROSS JOIN roles r WHERE u.user_name='"+who+"' AND r.role_name='"+role+"';");
 login(admin);add(39,200,["pm.test('64 original plus 5 storefront operations',()=>pm.expect(Object.values(pm.response.json().paths).flatMap(x=>Object.keys(x)).length).to.eql(69));"]);
 add(14,201,capture('categoryId'));add(15);add(16);add(14,201,capture('categoryId'));
 add(48);add(49);add(50);add(38);add(59);add(6);
 login(seller);add(21,201,capture('productId'));add(22);add(23);add(24);
 add(21,201,capture('productId'));add(6);
 login(buyer);add(3);add(4);add(5,204);add(7,201,capture('addressId'));add(9);add(10);add(11);add(12);add(7,201,capture('addressId'));
 add(13);add(17);add(18);add(19);add(20);add(22,403);add(59,403);
 add(40);add(40);add(41,200,["pm.test('One saved item',()=>pm.expect(pm.response.json().length).to.eql(1));"]);add(42);
 add(25,201,capture('cartId'));add(27);add(28);add(29);add(25,201);
 add(30,200,capture('orderId'));add(31);add(32);add(33);add(34);add(36);add(25,201);
 add(51,200,[...capture('orderId'),"pm.test('Discounted',()=>pm.expect(pm.response.json().totalAmount).to.eql(161.99));"],{checkoutKey:'second'+seed});
 add(44,400);add(65,403);add(6);
 login(seller);add(54,404);add(35,200,[],{target:'PROCESSING'});add(35,200,[],{target:'SHIPPED'});add(52);add(35,200,[],{target:'DELIVERED'});add(6);
 login(buyer);add(53);add(54);add(44);add(43,200,capture('reviewId','items[0].id'));add(45);
 add(55,200,capture('returnId','id'));add(55,400,[],{returnKey:'over'+seed});add(56);add(6);
 login(admin);add(8);add(26);add(46);add(57);add(65);add(65,400);
 for(const decision of ['APPROVED','RECEIVED'])add(58,200,[],{decision});
 add(66);add(66,400);add(64,200,["pm.test('Two entries',()=>pm.expect(pm.response.json().length).to.eql(2));"]);add(6);
 login(buyer);add(47);add(37,401);add(60,202);add(61,202);
 await batch();
 // Seed only hashed synthetic email codes in this disposable database. No Brevo calls.
 for(const [purpose,token] of [['VERIFY',verify],['RESET',reset]]){
  const hash=crypto.createHash('sha256').update(token).digest('hex');
  db("UPDATE account_action SET state='ISSUED', digest='"+hash+"' WHERE purpose='"+purpose+"' AND state='READY' AND user_id=(SELECT user_id FROM users WHERE user_name='"+buyer+"');");
 }
 add(62,200,[],{'vault:verification-code':verify});add(62,400,[],{'vault:verification-code':verify});
 const credentials={'vault:reset-code':reset,'vault:new-password':secret()};
 add(63,200,[],credentials);add(63,400,[],credentials);
 await batch();
 console.log({total,requests,assertions,failed,failures,covered:coverage.size,templates:templates.length});
 if(failures||coverage.size!==templates.length||!assertions)process.exitCode=1;
})().catch(e=>{console.error(e.name);process.exitCode=1});
