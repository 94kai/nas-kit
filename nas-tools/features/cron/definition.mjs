import { CronModule } from './index.mjs';
import { dataDir } from '../../server/service.mjs';

export default {name:'cron',title:'定时任务',async factory(){const module=new CronModule({dataDir});await module.initialize();return module;},help:{notes:'定时任务管理运行 NAS Tools 的用户在 NAS 上的 crontab，任务会以该用户身份执行任意命令。写入任务会同步系统 crontab。手动运行有真实副作用；仅按用户明确要求执行。外来条目冲突时不要默认 force。',routes:[['GET','/status','就绪状态、任务数、运行中的任务'],['GET','/jobs','任务列表、是否与 crontab 一致、工具箱之外的外来条目'],['POST','/jobs','{name,schedule,command,enabled?}'],['PUT','/jobs/<name>','先读取任务，提交 name,schedule,command,enabled'],['DELETE','/jobs/<name>','删除任务并更新 crontab'],['POST','/sync','{} 同步；仅经明确确认才可 force:true'],['POST','/run','{name,timeout?}，立即运行现有任务；timeout 毫秒'],['GET','/crontab','当前 crontab 全文'],['GET','/log?lines=100','最近执行日志，1–500 行']]}};
