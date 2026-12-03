import { CronModule } from './index.mjs';
import { dataDir } from '../../lib/module-host.mjs';
import { mountUtility } from '../../lib/utility-host.mjs';
export const inject=['connection','tools'];
export function apply(ctx){mountUtility(ctx,{name:'cron',title:'定时任务',async factory(){const module=new CronModule({dataDir});await module.initialize();return module;},userOnly:(path,method)=>method!=='GET',help:{notes:'定时任务管理运行 DSH 的用户在 NAS 上的 crontab，任务会以该用户身份执行任意命令。Agent 只能读取状态、任务列表、crontab 和执行日志；新建、修改、删除、同步与立即运行只能由用户在界面完成。',routes:[['GET','/status','就绪状态、任务数、运行中的任务'],['GET','/jobs','任务列表、是否与 crontab 一致、工具箱之外的外来条目'],['GET','/crontab','当前 crontab 全文'],['GET','/log?lines=100','最近执行日志，1–500 行']]}});}
