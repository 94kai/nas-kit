import { BillManagerModule } from './backend.mjs';
import { dataDir } from '../../server/service.mjs';

export default {name:'bill-manager',title:'记账单',async factory(){const module=new BillManagerModule({dataDir});await module.initialize();return module;},help:{notes:'只保存规则和账户映射；转换只处理本次提供的文件，不加载历史流水。',routes:[['GET','/rules','分类规则与支付宝付款方式过滤规则'],['GET','/summary','规则计数'],['PUT','/category-rules','{rules:[{keyword,primary,secondary}]}'],['PUT','/alipay-filter-rules','{rules:[{keyword}]}']]}};
