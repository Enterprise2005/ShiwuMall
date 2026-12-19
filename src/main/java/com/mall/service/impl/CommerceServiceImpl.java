package com.mall.service.impl;
import com.mall.exception.BusinessException;
import com.mall.mapper.CommerceMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.math.BigDecimal;
@Service
public class CommerceServiceImpl implements com.mall.service.CommerceService {
 private static final tools.jackson.databind.json.JsonMapper JSON=new tools.jackson.databind.json.JsonMapper();
 private final CommerceMapper db;
 public CommerceServiceImpl(CommerceMapper db){this.db=db;}
 private BusinessException bad(){return new BusinessException(400,"INVALID_COMMERCE","无效请求或当前状态不允许操作");}
 public List<Map<String,Object>> list(long user,String kind){return switch(kind){case "addresses"->db.addresses(user);case "cart"->db.cart(user);case "orders"->db.orders(user);case "aftersales"->db.aftersales(user);default->throw bad();};}
 private long number(Object n){try{return Long.parseLong(String.valueOf(n));}catch(Exception e){throw bad();}}
 private boolean flag(Map<String,Object>b,String k){if(!b.containsKey(k))return false;if(!(b.get(k) instanceof Boolean value))throw bad();return value;}
 private String str(Map<String,Object>b,String k){if(!(b.get(k) instanceof String value))throw bad();String s=value.strip();int max=switch(k){case "carrier","recipient"->80;case "tracking"->100;case "phone"->32;case "content"->2000;case "idempotencyKey"->100;default->500;};if(s.isEmpty()||s.length()>max||!java.nio.charset.StandardCharsets.UTF_8.newEncoder().canEncode(s))throw bad();return s;}
 @Transactional public Object address(long user,Map<String,Object>b){db.lockUser(user);boolean def=flag(b,"isDefault");if(def)db.clearDefault(user);db.insertAddress(user,str(b,"recipient"),str(b,"phone"),str(b,"detail"),def);return list(user,"addresses");}
 @Transactional public Object cart(long user,Map<String,Object>b){
  return updateCart(user,b,false);
 }
 @Transactional public Object addCart(long user,Map<String,Object>b){
  return updateCart(user,b,true);
 }
 private Object updateCart(long user,Map<String,Object>b,boolean append){
  long sku=number(b.get("skuId")),qty=number(b.get("quantity"));
  if(qty<(append?1:0)||qty>99)throw bad();
  db.lockUser(user);
  if(qty==0){
   db.deleteCart(user,sku);
  }else{
   // 先用当前读校验上架状态，并在写购物车前保持商品和规格的共享锁。
   BigDecimal price=db.lockCartPrice(sku);
   if(price==null)throw bad();
   if(append){
    Integer existing=db.cartQuantity(user,sku);
    if(existing!=null)qty+=existing;
    if(qty>99)throw new BusinessException(409,"CART_LIMIT","购物车同一规格最多99件");
   }
   db.upsertCart(user,sku,qty,price);
  }
  return list(user,"cart");
 }
 @Transactional(readOnly=true) public Object page(long actor,String kind,int page,int pageSize,String status,Long orderId,boolean admin){if(admin)requireAdmin(actor);if(!List.of("orders","aftersales").contains(kind)||!admin&&!kind.equals("orders")||page<1||page>100000||pageSize<1||pageSize>100||orderId!=null&&orderId<1)throw bad();status=status==null?"":status.trim();var allowed=kind.equals("orders")?List.of("UNPAID","PAID","SHIPPED","COMPLETED","CANCELLED","CLOSED","REFUNDED"):List.of("REQUESTED","REJECTED","REVOKED","RETURN_REQUIRED","RETURNED","REFUNDED");if(!status.isEmpty()&&!allowed.contains(status))throw bad();Long owner=admin?null:actor;return Map.of("items",db.pageRows(kind,owner,status,orderId,(page-1)*pageSize,pageSize),"total",db.pageCount(kind,owner,status,orderId),"page",page,"pageSize",pageSize);}
 // 比较用户确认的配送信息、商品规格及逐项价格。库存数量仍由下单时独立校验。
 private String quoteFingerprint(Map<String,Object> address,List<Map<String,Object>> items){
  var destination=Arrays.asList(address.get("id"),address.get("recipient"),address.get("phone"),address.get("detail"));
  var lines=items.stream().map(i->Arrays.asList(i.get("id"),i.get("product_name"),i.get("name"),
      i.get("specs"),i.get("price"),i.get("quantity"))).toList();
  var bytes=json(List.of(destination,lines)).getBytes(java.nio.charset.StandardCharsets.UTF_8);
  try{
   return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
  }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
 }
 @SuppressWarnings("unchecked") @Transactional public Object checkout(long user,Map<String,Object>b,boolean create){
 if(create)db.lockUser(user);
 String key=create?str(b,"idempotencyKey"):"";
 if(create){var old=db.findIdempotentOrder(user,key);if(!old.isEmpty())return old.get(0);}
 var addresses=db.ownedAddress(number(b.get("addressId")),user);if(addresses.isEmpty()){if(create&&b.containsKey("quoteFingerprint"))throw new BusinessException(409,"QUOTE_CHANGED","收货地址已失效，请重新选择");throw bad();}
 Object raw=b.get("items");if(!(raw instanceof List<?> values)||values.isEmpty()||values.size()>100)throw bad();
 List<Map<String,Object>> items=new ArrayList<>();Set<Long> seen=new HashSet<>();BigDecimal total=BigDecimal.ZERO;
 List<Map<String,Object>> requested=new ArrayList<>();for(Object v:values){if(!(v instanceof Map))throw bad();requested.add((Map<String,Object>)v);}requested.sort(Comparator.comparingLong(v->number(v.get("skuId"))));
 for(var v:requested){long id=number(v.get("skuId")),q=number(v.get("quantity"));if(q<1||q>99||!seen.add(id))throw bad();var rows=db.lockSku(id);if(rows.isEmpty())throw bad();var s=rows.get(0);if(number(s.get("stock"))-number(s.get("reserved"))<q)throw bad();total=total.add(( (BigDecimal)s.get("price")).multiply(BigDecimal.valueOf(q)));s.put("quantity",q);items.add(s);}
 if(total.compareTo(new BigDecimal("9999999999.99"))>0)throw bad();
 if(!create)return Map.of("total",total,"items",items,"address",addresses.get(0),
   "quoteFingerprint",quoteFingerprint(addresses.get(0),items));
 BigDecimal expected;try{expected=new BigDecimal(Objects.toString(b.get("expectedTotal"),""));if(expected.signum()<0||expected.compareTo(new BigDecimal("9999999999.99"))>0||expected.stripTrailingZeros().scale()>2)throw bad();}catch(NumberFormatException e){throw bad();}
 if(total.compareTo(expected)!=0)throw new BusinessException(409,"PRICE_CHANGED","商品价格已变化，请重新确认结算金额");
 if(b.containsKey("quoteFingerprint")&&!quoteFingerprint(addresses.get(0),items).equals(b.get("quoteFingerprint")))
  throw new BusinessException(409,"QUOTE_CHANGED","收货信息、商品规格或单价已变化，请重新确认结算信息");
 db.insertOrder(user,key,json(addresses.get(0)),total);long order=(db.lastInsertId().get(0).values().iterator().next() instanceof Number n ? n.longValue() : 0);
 for(var s:items){db.reserveStock(s.get("quantity"),s.get("id"));db.insertItem(order,s.get("id"),s.get("name"),s.get("price"),s.get("quantity"));db.snapshotSpecs(order,s.get("id"),s.get("specs"),s.get("product_name"),s.get("image_path_snapshot"));db.ledger(order,s.get("id"),"RESERVED",s.get("quantity"));
  // 当前事务已锁定用户。保留报价后其他页面追加的数量。
  long sku=number(s.get("id")),purchased=number(s.get("quantity"));
  if(db.deletePurchasedLine(user,sku,purchased)==0)db.subtractPurchasedQuantity(user,sku,purchased);
 }
 db.orderEvent(order,user,"CREATED");return db.order(order).get(0);
 }
 @Transactional public Object transition(long user,long id,String action,boolean admin){
  if(admin||action.equals("ship"))requireAdmin(user);
  var rows=db.lockOrder(id);
  if(rows.isEmpty())throw bad();
  var order=rows.get(0);
  if(!admin&&number(order.get("user_id"))!=user)throw bad();
  String from=switch(action){
   case "pay","cancel","close"->"UNPAID";
   case "ship"->"PAID";
   case "receive"->"SHIPPED";
   default->throw bad();
  };
  String to=switch(action){
   case "pay"->"PAID";
   case "cancel"->"CANCELLED";
   case "close"->"CLOSED";
   case "ship"->"SHIPPED";
   case "receive"->"COMPLETED";
   default->throw bad();
  };
  var status=order.get("status");
  if(to.equals(status))return order;
  // 超时任务先拿到锁时，支付页面同样需要知道订单已关闭。
  if(action.equals("pay")&&"CLOSED".equals(status))return order;
  if(!from.equals(status))throw bad();
  if((action.equals("ship")||action.equals("receive"))&&!db.pendingAftersales(id).isEmpty())throw bad();
  if(action.equals("pay")&&db.paymentExpired(id))to="CLOSED";
  if(from.equals("UNPAID")){
   boolean sold=to.equals("PAID");
   for(var item:db.orderItems(id)){
    var qty=item.get("quantity");
    var sku=item.get("sku_id");
    int changed=sold?db.payStock(qty,qty,sku):db.releaseStock(qty,sku);
    if(changed!=1)throw new BusinessException(409,"INVENTORY_CONFLICT","订单预占库存不一致，请联系管理员");
    db.ledger(id,sku,sold?"SOLD":"RELEASED",qty);
   }
   if(sold)db.payment(id,order.get("total"));
  }
  db.updateOrder(to,id);
  db.orderEvent(id,user,to);
  return db.order(id).get(0);
 }
 @Transactional(readOnly=true) public Object detail(long user,long id){var owned=db.ownedOrder(id,user);if(owned.isEmpty())throw bad();var o=owned.get(0);o.put("items",db.items(id));o.put("events",db.events(id));return o;}
 @Transactional public Object makeDefault(long user,long id){
  db.lockUser(user);
  db.clearDefault(user);
  if(db.makeDefault(user,id)!=1)throw bad();
  return list(user,"addresses");
 }
 @Transactional public Object editAddress(long user,long id,Map<String,Object>b){db.lockUser(user);boolean def=flag(b,"isDefault");if(def)db.clearDefault(user);if(db.updateAddress(str(b,"recipient"),str(b,"phone"),str(b,"detail"),def,id,user)!=1)throw bad();return list(user,"addresses");}
 @Transactional public void deleteAddress(long user,long id){db.lockUser(user);if(db.deleteAddress(id,user)!=1)throw bad();}
 private BusinessException aftersaleChanged(){
  return new BusinessException(409,"AFTERSALE_CHANGED","售后状态或申请内容已变化，请刷新后核对");
 }
 @Transactional public Object aftersale(long user,Map<String,Object>b){
  long id=number(b.get("orderId"));
  var owned=db.lockOwnedOrder(id,user);
  if(owned.isEmpty())throw bad();
  Object status=owned.get(0).get("status");
  if(!List.of("PAID","SHIPPED","COMPLETED").contains(status))throw bad();
  String type=str(b,"type"),reason=str(b,"reason");
  if(!type.equals("PAID".equals(status)?"REFUND":"RETURN"))throw bad();
  var pending=db.pendingAftersales(id);
  if(pending.isEmpty()){
   db.insertAftersale(id,user,type,reason);
  }else{
   var existing=pending.get(0);
   if(!"REQUESTED".equals(existing.get("status"))||!type.equals(existing.get("type"))
      ||!reason.equals(existing.get("reason")))throw aftersaleChanged();
  }
  return list(user,"aftersales");
 }
 @Transactional public Object audit(long actor,long id,String action){return audit(actor,id,action,Map.of());}
 @Transactional public Object audit(long actor,long id,String action,Map<String,Object>b){
  requireAdmin(actor);
  String auditReason=action.equals("reject")?str(b,"reason"):null;
  var found=db.aftersale(id);
  if(found.isEmpty())throw bad();
  long order=number(found.get(0).get("order_id"));
  db.lockOrder(order);
  var sale=db.lockAftersale(id).get(0);
  String status=String.valueOf(sale.get("status"));
  boolean isReturn="RETURN".equals(sale.get("type"));
  boolean requested="REQUESTED".equals(status);
  // 重试相同操作只返回原结果，过期页面提交的相反决定必须提示冲突。
  if("REJECTED".equals(status)&&action.equals("reject")&&auditReason.equals(sale.get("audit_reason")))return sale;
  if("RETURN_REQUIRED".equals(status)&&action.equals("approve")&&isReturn)return sale;
  if("REFUNDED".equals(status)&&action.equals(isReturn?"receive":"approve"))return sale;
  if(requested&&action.equals("reject")){
   db.rejectAftersale(id,auditReason);
  }else if(requested&&action.equals("approve")&&isReturn){
   db.approveReturn(id);
  }else if((requested&&action.equals("approve")&&!isReturn)
           ||("RETURNED".equals(status)&&action.equals("receive")&&isReturn)){
   for(var item:db.orderItems(order)){
    if(db.restock(item.get("quantity"),item.get("sku_id"))!=1)
     throw new BusinessException(409,"INVENTORY_CAPACITY","库存达到上限，请先调整库存后重试退款");
    db.ledger(order,item.get("sku_id"),"REFUNDED",item.get("quantity"));
   }
   if(db.refundPayment(order)!=1)
    throw new BusinessException(409,"PAYMENT_CONFLICT","支付记录与订单不一致，退款未执行，请核对支付记录");
   db.refundOrder(order);
   db.orderEvent(order,actor,"REFUNDED");
   db.refundAftersale(id);
  }else throw aftersaleChanged();
  db.managementAudit(actor,"AFTERSALE_"+action,String.valueOf(id));
  return db.aftersale(id).get(0);
 }
 @Transactional public Object returned(long user,long id,Map<String,Object>b){
  String tracking=str(b,"tracking");
  var rows=db.lockAftersale(id);
  if(rows.isEmpty()||number(rows.get(0).get("user_id"))!=user)throw bad();
  var sale=rows.get(0);
  if("RETURN_REQUIRED".equals(sale.get("status"))){
   if(db.markReturned(id,user,tracking)!=1)throw aftersaleChanged();
  }else if(!"RETURN".equals(sale.get("type"))||!List.of("RETURNED","REFUNDED").contains(sale.get("status"))
           ||!tracking.equals(sale.get("tracking")))throw aftersaleChanged();
  return list(user,"aftersales");
 }
 @Transactional public Object review(long user,Map<String,Object>b){
  long order=number(b.get("orderId")),sku=number(b.get("skuId")),rating=number(b.get("rating"));
  if(rating<1||rating>5)throw bad();
  String content=str(b,"content");
  boolean anonymous=flag(b,"anonymous");
  if(db.lockReviewableOrder(order,user,sku)==null)throw bad();
  db.insertReview(user,order,sku,rating,content,anonymous);
  return Map.of("saved",true);
 }
 public List<Map<String,Object>> expired(){return db.expiredOrders();}

 private String json(Object value){try{return JSON.writeValueAsString(value);}catch(Exception e){throw bad();}}
 private void requireAdmin(long actor){if(db.adminActor(actor).isEmpty())throw new BusinessException(403,"FORBIDDEN","需要管理员权限");}
 public Object adminList(long actor,String kind){requireAdmin(actor);return kind.equals("orders")?db.adminOrders():db.adminAftersales();}
 public Object productReviews(long id){return db.productReviews(id);}
 @Transactional public void revoke(long user,long id){
  if(db.revoke(id,user)==1)return;
  var rows=db.lockAftersale(id);
  if(rows.isEmpty()||number(rows.get(0).get("user_id"))!=user)throw bad();
  if(!"REVOKED".equals(rows.get(0).get("status")))throw aftersaleChanged();
 }
public Object returnAddress(){return db.returnAddress().get(0);}
@Transactional public void setReturnAddress(long actor,Map<String,Object>b){requireAdmin(actor);db.setReturnAddress(str(b,"address"));db.managementAudit(actor,"RETURN_ADDRESS","settings");}
@Transactional public Object ship(long actor,long id,Map<String,Object>b){requireAdmin(actor);String carrier=str(b,"carrier"),tracking=str(b,"tracking");var rows=db.lockOrder(id);if(rows.isEmpty())throw bad();var order=rows.get(0);if(order.get("status").equals("SHIPPED")){if(!carrier.equals(order.get("carrier"))||!tracking.equals(order.get("tracking")))throw bad();return order;}transition(actor,id,"ship",true);db.shipping(id,carrier,tracking);db.managementAudit(actor,"SHIP",String.valueOf(id));return db.order(id).get(0);}
@Transactional(readOnly=true) public Object adminDetail(long actor,long id){requireAdmin(actor);var rows=db.order(id);if(rows.isEmpty())throw bad();var order=rows.get(0);order.put("items",db.items(id));order.put("events",db.events(id));return order;}
}
