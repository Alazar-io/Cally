# CallScope ProGuard / R8 Rules (Release)
# Room entities, DAOs, and WorkManager Workers are retained via consumer rules
# bundled in AndroidX libraries; keep our BackupModels & Worker explicit as safeguards.
-keep class com.callscope.app.data.sync.CallLogSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.callscope.app.data.local.entity.** { *; }
-keep class com.callscope.app.domain.backup.** { *; }
