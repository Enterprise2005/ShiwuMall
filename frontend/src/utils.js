export const statusLabels={CREATED:'创建订单',UNPAID:'待支付',PAID:'待发货',SHIPPED:'待收货',COMPLETED:'已完成',CANCELLED:'已取消',CLOSED:'超时关闭',REFUNDED:'已退款',PENDING:'待审核',REQUESTED:'待审核',APPROVED:'审核通过',DRAFT:'草稿',PUBLISHED:'已发布',ARCHIVED:'已归档',RETURN_REQUIRED:'待退货',RETURNED:'待验收',REJECTED:'已拒绝',REVOKED:'已撤销'}
export function checkoutItems(items){const selected=items.filter(i=>i.selected!==false);if(!selected.length)throw new Error('请至少选择一件商品');return selected.map(i=>{const issue=cartIssue(i);if(issue)throw new Error(issue);const skuId=Number(i.sku_id||i.skuId),quantity=Number(i.quantity);if(!Number.isInteger(skuId)||skuId<1||!Number.isInteger(quantity)||quantity<1||quantity>99)throw new Error('商品数量应为1到99的整数');return {skuId,quantity}})}
export function money(value){return Number(value??0).toFixed(2)}

export function cartIssue(item){if(item.product_enabled===false||item.product_enabled===0||item.sku_enabled===false||item.sku_enabled===0)return '商品或规格已下架，请移除后重新选购';if(!Number.isInteger(Number(item.quantity))||item.quantity<1||item.quantity>99)return '数量应为1到99的整数';const available=item.available??(item.stock===undefined?undefined:item.stock-(item.reserved||0));if(available!==undefined&&Number(item.quantity)>Number(available))return '可售库存不足，请调整数量';return ''}

export function displayTime(value){if(!value)return "—";const date=new Date(value);return Number.isNaN(date.getTime())?"时间格式异常":new Intl.DateTimeFormat("zh-CN",{timeZone:"Asia/Shanghai",year:"numeric",month:"2-digit",day:"2-digit",hour:"2-digit",minute:"2-digit"}).format(date)}

export function addressText(value){if(!value)return "未提供收货信息";try{const address=typeof value==="string"?JSON.parse(value):value;return [address.recipient,address.phone,address.detail].filter(Boolean).join(" · ")||"未提供收货信息"}catch{return String(value)}}

export function orderItemImage(item){return typeof item.image_snapshot==='string'&&item.image_snapshot&&['image/png','image/jpeg'].includes(item.image_mime)?'data:'+item.image_mime+';base64,'+item.image_snapshot:item.image_path_snapshot||''}
