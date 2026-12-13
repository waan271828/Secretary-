package com.secretary.planner

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

internal object AppPresence{
    var timer:java.lang.ref.WeakReference<FocusTimer>?=null
    var action:((android.content.Intent)->Boolean)?=null
    val lock=Any()
    @Volatile var active=false
}
internal object BackgroundSync{
    fun requestNow(context:Context){
        val constraints=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        WorkManager.getInstance(context).enqueueUniqueWork("secretary-widget-sync",ExistingWorkPolicy.KEEP,OneTimeWorkRequestBuilder<SheetsWorker>().setConstraints(constraints).setInputData(workDataOf("manual" to true)).build())
    }
    fun schedule(context:Context,immediate:Boolean=false){
        val prefs=context.getSharedPreferences("secretary-sheets",Context.MODE_PRIVATE)
        val enabled=context.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE).getBoolean("backgroundSync",false)
        val manager=WorkManager.getInstance(context)
        if(!enabled||!prefs.contains("secret")){
            manager.cancelUniqueWork("secretary-background");manager.cancelUniqueWork("secretary-background-now");return
        }
        val constraints=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        manager.enqueueUniquePeriodicWork("secretary-background",ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SheetsWorker>(15,TimeUnit.MINUTES).setConstraints(constraints).build())
        if(immediate)manager.enqueueUniqueWork("secretary-background-now",ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SheetsWorker>().setConstraints(constraints).build())
    }
}
class SheetsWorker(context:Context,params:WorkerParameters):Worker(context,params){
    override fun doWork():Result{
        if(AppPresence.active)return Result.success()
        if(!inputData.getBoolean("manual",false)&&!applicationContext.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE).getBoolean("backgroundSync",false))return Result.success()
        val connection=SheetsConnection(applicationContext)
        if(!connection.configured)return Result.success()
        val store=Store(applicationContext)
        // A second worker cannot enter the same sync transaction.
        synchronized(workerLock){
            if(AppPresence.active)return Result.success()
            try{
                val snapshot = store.openPlanner()
                if (snapshot.unsaved) return Result.retry()
                var state = snapshot.state
                fun persist(next:State):Boolean{
                    if(next==state)return !AppPresence.active
                    state = store.updateInactive(state, next) ?: return false
                    return true
                }
                val pulled=connection.fetch()
                if(AppPresence.active)return Result.retry()
                val remote=pulled.data.tasks.associateBy{it.id}.toMutableMap()
                val deleted=pulled.data.deletedIds.toMutableSet()
                var conflicts=0
                if(pulled.catalog!=null){
                    val merged=CollectionCatalog.merge(state,pulled.catalog)
                    if(!persist(merged.first))return Result.retry()
                    conflicts+=merged.second.size
                    if(connection.twoWay)for(id in state.collectionPending){
                        if(merged.second.any{it.id==id})continue
                        if(AppPresence.active||isStopped)return Result.retry()
                        val record=state.collections[id]?:continue
                        val response=connection.pushCollection(record,state.collectionBase[id])
                        if(response.conflict){conflicts++;continue}
                        val saved=response.record?:return Result.retry()
                        if(saved.id!=id||!persist(CollectionCatalog.acknowledge(state,record,saved)))return Result.retry()
                    }
                }
                if(connection.twoWay&&pulled.protocol==2)for(id in state.pendingSync.keys){
                    if(AppPresence.active||isStopped)return Result.retry()
                    val sent=state.tasks.find{it.id==id}
                    val key="sheet:"+id.removePrefix("sheet:")
                    val decision=TwoWaySync.decide(id,state.pendingSync[id]?:continue,sent,remote[key],key in deleted)
                    if(decision.conflict){conflicts++;continue}
                    if(decision.clear||decision.already!=null){
                        if(!persist(TwoWaySync.acknowledge(state,id,sent,decision.already,sent==null)))return Result.retry()
                        continue
                    }
                    val write=decision.write?:continue
                    val response=connection.push(write)
                    if(response.conflict){conflicts++;continue}
                    val task=response.data?.tasks?.singleOrNull()
                    val removed=response.data?.deletedIds?.contains(key)==true
                    if((write.deleted&&!removed)||(!write.deleted&&task?.id!=key))return Result.retry()
                    if(task!=null)remote[key]=task
                    if(removed){remote.remove(key);deleted.add(key)}
                    if(!persist(TwoWaySync.acknowledge(state,id,sent,task,removed)))return Result.retry()
                }
                val plan=TwoWaySync.pull(state,SheetImportResult(remote.values.toList(),pulled.data.rejected,deleted))
                if(!persist(state.copy(tasks=plan.tasks)))return Result.retry()
                connection.record(plan.added,plan.updated,plan.protectedIds.size+conflicts,pulled.data.rejected.size)
                DeviceFeatures.refresh(applicationContext,state)
                return Result.success()
            }catch(e:Exception){return Result.retry()}
        }
    }
    companion object{private val workerLock=Any()}
}
