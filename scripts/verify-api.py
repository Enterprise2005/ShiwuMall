"""Non-destructive HTTP checks against the independent local demo instance."""
import json,urllib.request,urllib.error,http.cookiejar,time
from pathlib import Path
BASE='http://127.0.0.1:8090/api'
class Client:
 def __init__(self):
  self.opener=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
  self.token=self.call('/auth/csrf')['token']
 def call(self,path,method='GET',body=None,expected=200):
  data=None if body is None else json.dumps(body).encode()
  req=urllib.request.Request(BASE+path,data=data,method=method,headers={'Content-Type':'application/json','X-CSRF-Token':getattr(self,'token','')})
  try:
   with self.opener.open(req,timeout=10) as response: status=response.status; result=json.load(response)
  except urllib.error.HTTPError as response:status=response.code;result=json.load(response)
  assert status==expected,(path,status,result.get('message'))
  return result.get('data')
def main():
 c=Client();name='smoke_'+str(time.time_ns())[-15:]
 user=c.call('/auth/register','POST',{'username':name,'password':'Only-local-test-1234','nickname':'验收用户'})
 assert c.call('/auth/me')['id']==user['id']
 c.call('/admin/users',expected=403)
 products=c.call('/products'); assert products,'demo products missing'
 c.call('/addresses','POST',{'recipient':'演示用户','phone':'13800000000','detail':'演示地址，仅供测试','isDefault':True})
 addresses=c.call('/addresses'); aid=addresses[-1]['id']
 other=Client();other.call('/auth/register','POST',{'username':name+'b','password':'Only-local-test-1234','nickname':'其他用户'})
 assert all(a['id']!=aid for a in other.call('/addresses'))
 chat=c.call('/chat','POST',{'message':'查询我的订单','budget':1000});assert isinstance(chat['degraded'],bool) and chat['orders']==[] and chat['answer']
 assert not other.call('/chat')
 c.call('/chat','DELETE');assert not c.call('/chat')
 c.call('/auth/logout','POST',{});c.call('/auth/me',expected=401)
 settings=json.loads((Path(__file__).resolve().parents[1]/'.runtime/credentials.local.json').read_text(encoding='utf-8-sig'))
 admin=Client();admin.call('/auth/login','POST',{'username':'admin','password':settings['demoAdminPassword']})
 admin.call('/admin/users');admin.call('/admin/catalog/dashboard');admin.call('/admin/commerce/orders')
 print('PASS: registration/session/role/address isolation/chat isolation/own orders/logout/admin APIs')
if __name__=='__main__':main()
