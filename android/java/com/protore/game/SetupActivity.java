package com.protore.game;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.Os;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The single launcher page: validates files, imports drivers/saves, and starts the game. */
public class SetupActivity extends Activity {
    static final String PREFS_NAME = "controls";
    static final String PREF_SKIP_LAUNCH = "skip_launcher_page";
    private static final String PREF_GAME_DIRECTORY = "launcher_game_directory";
    private static final String PREF_GAME_IMPORT_PARENT = "launcher_game_import_parent";
    private static final String PREF_DRIVER_MAIN = "launcher_driver_main";
    private static final String DLL = "prototypeenginef.dll";
    private static final int REQUEST_STORAGE = 1;
    private static final int REQUEST_GAME_DIRECTORY = 2;
    private static final int REQUEST_DRIVER = 3;
    private static final int REQUEST_SAVE_IMPORT = 4;
    private static final int REQUEST_SAVE_EXPORT = 5;
    private static final int REQUEST_SAVE_ARCHIVE = 6;
    private static final int REQUEST_GAME_ARCHIVE = 7;
    private static final int REQUEST_GAME_IMPORT_PARENT = 8;

    private static final int BACKGROUND = Color.rgb(17, 20, 18);
    private static final int SURFACE = Color.rgb(26, 30, 27);
    private static final int RED = Color.rgb(164, 58, 66);
    private static final int YELLOW = Color.rgb(255, 209, 93);
    private static final int TEXT = Color.rgb(241, 243, 238);
    private static final int MUTED = Color.rgb(168, 176, 167);
    private static final int BLUE = Color.rgb(155, 197, 210);

    static final String CREDIT = "源代码：VinTeRuS；优化：B站-风流倜傥你杰森";
    static final String SETTINGS_CREDIT = "作者：B站-风流倜傥你杰森；源代码：VinTeRuS";
    static final String SETTINGS_SUPPORT_URL = "https://space.bilibili.com/1927576";

    private SharedPreferences prefs;
    private File currentGameDirectory;
    private List<String> currentMissing = Collections.emptyList();
    private File pendingSaveExport;
    private boolean refreshing;
    private LauncherRadarTask radarTask;
    private String radarStatus;
    private File radarStatusDirectory;
    private boolean importingArchive;
    private boolean pendingImportPicker;
    private String importStatus;
    private TextView importProgress;
    private AlertDialog gameImportDialog;
    private TextView gameImportStage;
    private TextView gameImportAmount;
    private TextView gameImportFile;
    private TextView radarProgress;
    private ScrollView pageScroll;

    static void openSupport(android.content.Context context) {
        openUrl(context, SETTINGS_SUPPORT_URL);
    }

    static void openSettingsSupport(android.content.Context context) {
        openUrl(context, SETTINGS_SUPPORT_URL);
    }

    private static void openUrl(android.content.Context context, String url) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
            // A browser may not be installed.
        }
    }

    @Override
    protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        radarTask=new LauncherRadarTask(command->new Thread(command,"launcher-radar-archive").start(),
                this::runOnUiThread,new LauncherRadarTask.Listener(){
            public void started(File game,int mode,boolean launchAfter){
                setRadarStatus(game,launchAfter?"正在核对雷达布局…":"正在应用雷达位置…");
                renderPage(null);
            }
            public void progress(File game,String message){
                android.util.Log.i("ProtoRE","radar-archive: "+message);
                if(!isFinishing()&&!isDestroyed())setRadarStatus(game,message);
            }
            public void applied(File game,int mode,RadarArchivePatch.Result result,boolean launchAfter){
                prefs.edit().putInt(RadarPositionConfig.KEY,mode).apply();
                android.util.Log.i("ProtoRE","radar-archive: "+result.message);
                if(isFinishing()||isDestroyed())return;
                setRadarStatus(game,RadarPositionConfig.appliedLabel(mode));
                if(launchAfter)startPreparedGame(game);
                else renderPage(null);
            }
            public void failed(File game,int mode,Exception error,boolean launchAfter){
                android.util.Log.e("ProtoRE","radar-archive: preparation failed",error);
                if(isFinishing()||isDestroyed())return;
                setRadarStatus(game,"应用失败："+safeMessage(error));
                renderPage(null);
                new AlertDialog.Builder(SetupActivity.this).setTitle("雷达设置未能应用")
                        .setMessage(safeMessage(error)+"\n已保留之前的选择，请重新检查文件后再试。")
                        .setPositiveButton("知道了",null).show();
            }
        });
        refreshGameDirectory();
        if (prefs.getInt(PREF_SKIP_LAUNCH, 0) != 0 && isGameReady()) {
            launchGame();
            return;
        }
        renderPage(null);
    }

    private File appGame() {
        File base = getExternalFilesDir(null);
        return base == null ? null : new File(base, "game");
    }

    private File sharedGame() {
        return new File(Environment.getExternalStorageDirectory(), "Prototype");
    }

    private File saveDocuments() {
        File base = getExternalFilesDir(null);
        return base == null ? new File(getFilesDir(), "native_c/Users/Player/Documents")
                : new File(base, "native_c/Users/Player/Documents");
    }

    private boolean hasSharedAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isAppGame(File dir) {
        if(isDefaultGame(dir))return true;
        File base=getExternalFilesDir(null);if(dir==null||base==null)return false;
        try{return dir.getCanonicalPath().startsWith(new File(base,"imported-games").getCanonicalPath()+File.separator);}
        catch(IOException e){return false;}
    }

    private boolean isDefaultGame(File dir) {
        File app = appGame();
        if (dir == null || app == null) return false;
        try {
            return dir.getCanonicalPath().equals(app.getCanonicalPath());
        } catch (IOException e) {
            return false;
        }
    }

    private void refreshGameDirectory() {
        String saved = prefs.getString(PREF_GAME_DIRECTORY, "");
        File selected = saved.isEmpty() ? null : new File(saved);
        if (selected == null) {
            File app = appGame();
            if (app != null && missing(app).isEmpty()) selected = app;
        }
        if (selected == null && hasSharedAccess()) {
            File shared = sharedGame();
            if (missing(shared).isEmpty()) selected = shared;
        }
        if (selected == null) {
            File app = appGame();
            if (app != null && new File(app, DLL).isFile()) selected = app;
        }
        if (selected == null && hasSharedAccess()) {
            File shared = sharedGame();
            if (new File(shared, DLL).isFile()) selected = shared;
        }
        currentGameDirectory = selected;
        currentMissing = missing(selected);
        if (selected != null && currentMissing.isEmpty())
            prefs.edit().putString(PREF_GAME_DIRECTORY, selected.getAbsolutePath()).apply();
    }

    private boolean isGameReady() {
        return currentGameDirectory != null && currentMissing.isEmpty()
                && (isAppGame(currentGameDirectory) || hasSharedAccess());
    }

    private static List<String> missing(File dir) {
        return GameArchiveImport.missing(dir);
    }

    private void launchGame() {
        if(isPreparingRadar()||importingArchive)return;
        if(ProtoActivity.hasRunningGame()){
            startActivity(new Intent(this,ProtoActivity.class));finish();return;
        }
        prepareRadar(prefs.getInt(RadarPositionConfig.KEY,0),true);
    }

    private boolean isPreparingRadar(){return radarTask!=null&&radarTask.busy();}

    private void setRadarStatus(File game,String message){
        radarStatusDirectory=game;radarStatus=message;
        if(radarProgress!=null&&game.equals(currentGameDirectory))radarProgress.setText(message);
    }

    private void selectRadarPosition(int mode){
        prepareRadar(mode,false);
    }

    private void prepareRadar(int mode,boolean launchAfter){
        if(isPreparingRadar()||importingArchive)return;
        if(ProtoActivity.hasRunningGame()){
            Toast.makeText(this,"请先完全退出游戏，再修改雷达位置。",Toast.LENGTH_LONG).show();
            return;
        }
        refreshGameDirectory();
        if (!isGameReady()) {
            renderPage("游戏目录未通过检查，请重新选择或检查文件。");
            return;
        }
        radarTask.begin(currentGameDirectory,RadarPositionConfig.sanitizeIndex(mode),launchAfter);
    }

    private void startPreparedGame(File game) {
        try {
            if (isDefaultGame(game)) Os.unsetenv("PROTORE_GAME");
            else Os.setenv("PROTORE_GAME", game.getAbsolutePath(), true);
        } catch (ErrnoException ignored) {
            // The native side falls back to its app-specific game directory.
        }
        File driver = installCustomDriver();
        try {
            if (driver == null) Os.unsetenv("PROTORE_CUSTOM_DRIVER");
            else Os.setenv("PROTORE_CUSTOM_DRIVER", driver.getAbsolutePath(), true);
        } catch (ErrnoException ignored) {
            // Bundled drivers remain available if the custom driver cannot be selected.
        }
        startActivity(new Intent(this, ProtoActivity.class));
        finish();
    }

    private File installCustomDriver() {
        File externalBase = getExternalFilesDir(null);
        File imported = externalBase == null ? null : new File(externalBase, "driver");
        File privateDir = new File(getFilesDir(), "driver");
        if (imported == null || !imported.isDirectory()) {
            LauncherArchive.clearDriverLibraries(privateDir);
            return null;
        }
        String main = prefs.getString(PREF_DRIVER_MAIN, "");
        if (main.isEmpty()) {
            File[] candidates = imported.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".so"));
            if (candidates == null || candidates.length == 0) {
                LauncherArchive.clearDriverLibraries(privateDir);
                return null;
            }
            Arrays.sort(candidates, (a, b) -> Boolean.compare(!preferredDriver(a.getName()), !preferredDriver(b.getName())));
            main = candidates[0].getName();
        }
        try {
            LauncherArchive.syncDriverLibraries(imported, privateDir, main);
            return new File(privateDir, main);
        } catch (IOException e) {
            Toast.makeText(this, "自定义驱动不可用，已恢复系统默认", Toast.LENGTH_LONG).show();
            LauncherArchive.clearDriverLibraries(privateDir);
            return null;
        }
    }

    private static boolean preferredDriver(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equals("libvulkan_freedreno.so") || lower.equals("libvulkan_freedreno_next.so")
                || lower.startsWith("libvulkan_");
    }

    private String driverStatus() {
        String main = prefs.getString(PREF_DRIVER_MAIN, "");
        if (!main.isEmpty()) return "当前：" + main;
        File base = getExternalFilesDir(null);
        File dir = base == null ? null : new File(base, "driver");
        File[] files = dir == null ? null : dir.listFiles((parent, name) -> name.toLowerCase(Locale.ROOT).endsWith(".so"));
        return files != null && files.length > 0 ? "当前：自定义驱动" : "当前：系统默认";
    }

    private void requestAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            requestPermissions(new String[] {Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_STORAGE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!refreshing && prefs != null && getWindow().getDecorView().getRootView() != null) {
            refreshGameDirectory();
            renderPage(null);
            resumeImportPicker();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        refreshGameDirectory();
        renderPage(null);
        if(code==REQUEST_STORAGE)resumeImportPicker();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) {
            if (request == REQUEST_GAME_DIRECTORY || request == REQUEST_DRIVER || request == REQUEST_SAVE_IMPORT
                    || request == REQUEST_SAVE_ARCHIVE || request == REQUEST_GAME_ARCHIVE
                    || request == REQUEST_GAME_IMPORT_PARENT)
                renderPage(null);
            if (request == REQUEST_SAVE_EXPORT) {
                pendingSaveExport = null;
                renderPage(null);
            }
            return;
        }
        Uri uri = data.getData();
        if (request == REQUEST_GAME_DIRECTORY) onGameDirectorySelected(uri, data);
        else if (request == REQUEST_DRIVER) onDriverSelected(uri);
        else if (request == REQUEST_SAVE_IMPORT) onSavePackageSelected(uri);
        else if (request == REQUEST_SAVE_EXPORT) onSaveSingleExport(uri);
        else if (request == REQUEST_SAVE_ARCHIVE) onSavePackageExport(uri);
        else if (request == REQUEST_GAME_ARCHIVE) onGamePackageSelected(uri);
        else if (request == REQUEST_GAME_IMPORT_PARENT) onGameImportParentSelected(uri, data);
    }

    private File gameImportParent(){
        String path=prefs.getString(PREF_GAME_IMPORT_PARENT,"");
        return path.isEmpty()?Environment.getExternalStorageDirectory():new File(path);
    }

    private File gameImportTarget(){return GameArchiveImport.destination(gameImportParent());}

    private void chooseGameImportParent(){
        if(importingArchive||isPreparingRadar())return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,REQUEST_GAME_IMPORT_PARENT);}
        catch(Exception e){Toast.makeText(this,"无法打开文件夹选择器",Toast.LENGTH_LONG).show();}
    }

    private void onGameImportParentSelected(Uri uri,Intent result){
        File selected=resolveLocalTree(uri);
        try{
            if(selected==null)throw new IOException("请选择设备本地或 SD 卡中的父文件夹");
            File parent=GameArchiveImport.selectedParent(selected);
            int flags=result.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try{getContentResolver().takePersistableUriPermission(uri,flags);}catch(Exception ignored){}
            prefs.edit().putString(PREF_GAME_IMPORT_PARENT,parent.getAbsolutePath()).apply();
            updateImportStatus("游戏将导入到："+GameArchiveImport.destination(parent).getAbsolutePath());
        }catch(IOException e){Toast.makeText(this,safeMessage(e),Toast.LENGTH_LONG).show();}
        renderPage(null);
    }

    private void resumeImportPicker(){
        if(pendingImportPicker&&hasSharedAccess()){pendingImportPicker=false;chooseGamePackage();}
    }

    private boolean handleExistingImportTarget(){
        File target=gameImportTarget();
        GameArchiveImport.TargetState state=GameArchiveImport.inspect(target);
        if(state==GameArchiveImport.TargetState.AVAILABLE)return false;
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("导入位置已存在")
                .setNegativeButton("取消",null);
        if(state==GameArchiveImport.TargetState.COMPLETE){
            dialog.setMessage(target.getAbsolutePath()+"\n已找到完整的游戏文件，可以直接使用。")
                    .setPositiveButton("使用已有游戏",(d,w)->{
                        prefs.edit().putString(PREF_GAME_DIRECTORY,target.getAbsolutePath()).apply();
                        updateImportStatus("已选中现有的 Prototype 游戏目录。");
                        refreshGameDirectory();renderPage(null);
                    }).setNeutralButton("更换位置",(d,w)->chooseGameImportParent());
        }else{
            dialog.setMessage(target.getAbsolutePath()+"\n此位置已被占用。为保留现有内容，请选择其他父文件夹。")
                    .setPositiveButton("更换位置",(d,w)->chooseGameImportParent());
        }
        dialog.show();return true;
    }

    private void chooseGamePackage(){
        if(importingArchive||isPreparingRadar())return;
        if(!hasSharedAccess()){
            pendingImportPicker=true;
            updateImportStatus("导入到共享存储需要文件访问授权，授权后将继续选择压缩包。");
            renderPage(null);requestAccess();return;
        }
        pendingImportPicker=false;
        if(handleExistingImportTarget())return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        try{startActivityForResult(intent,REQUEST_GAME_ARCHIVE);}
        catch(Exception e){Toast.makeText(this,"无法打开文件选择器",Toast.LENGTH_LONG).show();}
    }

    private void updateImportStatus(String message){
        importStatus=message;if(importProgress!=null)importProgress.setText(message);
    }

    private void showGameImportDialog(){
        dismissGameImportDialog();
        LinearLayout content=column();
        content.setPadding(dp(22),dp(18),dp(22),dp(18));
        content.setBackground(shape(SURFACE,RED));
        content.setKeepScreenOn(true);
        content.addView(label("正在导入游戏",18,TEXT,true));
        gameImportStage=label("正在读取压缩包…",14,TEXT,false);
        content.addView(gameImportStage,margin(-1,-2,14));
        // ZIP/7z/RAR streams do not all expose a total uncompressed size.
        // Keep the bar indeterminate until validation and final placement finish.
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        bar.setIndeterminateTintList(ColorStateList.valueOf(RED));
        content.addView(bar,margin(-1,dp(6),10));
        gameImportAmount=label("正在准备导入…",12,BLUE,false);
        content.addView(gameImportAmount,margin(-1,-2,10));
        gameImportFile=label("较大的压缩包需要一些时间，请耐心等待。",11,MUTED,false);
        gameImportFile.setMinLines(2);gameImportFile.setMaxLines(2);
        gameImportFile.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        content.addView(gameImportFile,margin(-1,-2,5));
        content.addView(label("导入完成前，请勿关闭游戏或清理后台，请保持此页面开启。",13,YELLOW,true),margin(-1,-2,12));
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        gameImportDialog=new AlertDialog.Builder(this).setView(scroll).setCancelable(false).create();
        gameImportDialog.setCanceledOnTouchOutside(false);
        gameImportDialog.show();
        if(gameImportDialog.getWindow()!=null){
            gameImportDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width=Math.min(dp(480),getResources().getDisplayMetrics().widthPixels-dp(32));
            gameImportDialog.getWindow().setLayout(width,android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void updateGameImportProgress(String entry,long bytes,int files){
        boolean reading="正在读取压缩包".equals(entry);
        boolean checking=GameArchiveImport.CHECKING.equals(entry)||"解压完成".equals(entry);
        boolean arranging=GameArchiveImport.ARRANGING.equals(entry);
        String stage=reading?"正在读取压缩包":checking?GameArchiveImport.CHECKING:
                arranging?GameArchiveImport.ARRANGING:"正在解压游戏文件";
        String amount=(reading?"已读取 ":"已解压 ")+String.format(Locale.ROOT,"%.1f MB",bytes/1048576.0)
                +(reading?"":" · "+files+" 个文件");
        String detail=reading||checking||arranging?"较大的压缩包需要一些时间，请耐心等待。":entry;
        updateImportStatus(stage+"\n"+amount+(reading||checking||arranging?"":"\n"+entry));
        if(gameImportStage!=null)gameImportStage.setText(stage);
        if(gameImportAmount!=null)gameImportAmount.setText(amount);
        if(gameImportFile!=null)gameImportFile.setText(detail);
    }

    private void dismissGameImportDialog(){
        if(gameImportDialog!=null){gameImportDialog.dismiss();gameImportDialog=null;}
        gameImportStage=null;gameImportAmount=null;gameImportFile=null;
    }

    @Override
    protected void onDestroy(){
        dismissGameImportDialog();
        super.onDestroy();
    }

    private void onGamePackageSelected(Uri uri){
        if(importingArchive||isPreparingRadar())return;
        String name=displayName(uri);
        if(!MultiArchive.isPackage(name)){
            Toast.makeText(this,"请选择 ZIP、7z 或 RAR 游戏压缩包",Toast.LENGTH_LONG).show();return;
        }
        importGamePackage(uri);
    }

    private void importGamePackage(Uri uri){
        if(importingArchive||isPreparingRadar())return;
        if(!hasSharedAccess()){
            updateImportStatus("文件访问权限已关闭，请重新授权后导入。");renderPage(null);return;
        }
        if(handleExistingImportTarget())return;
        final File parent=gameImportParent();
        importingArchive=true;updateImportStatus("正在读取游戏压缩包…");renderPage(null);
        showGameImportDialog();
        new Thread(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("无法读取所选压缩包");
                File installed=GameArchiveImport.importPackage(in,parent,(entry,bytes,files)->{
                    runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())updateGameImportProgress(entry,bytes,files);});
                });
                prefs.edit().putString(PREF_GAME_DIRECTORY,installed.getAbsolutePath()).apply();
                runOnUiThread(()->{
                    importingArchive=false;if(isFinishing()||isDestroyed())return;
                    dismissGameImportDialog();
                    updateImportStatus("导入完成，已选中："+installed.getAbsolutePath());
                    refreshGameDirectory();renderPage(null);
                });
            }catch(Exception error){
                android.util.Log.e("ProtoRE","game-import: failed",error);
                runOnUiThread(()->{
                    importingArchive=false;if(isFinishing()||isDestroyed())return;
                    dismissGameImportDialog();
                    updateImportStatus("导入失败："+safeMessage(error));renderPage(null);
                    new AlertDialog.Builder(this).setTitle("游戏导入未完成").setMessage(safeMessage(error))
                            .setPositiveButton("知道了",null).show();
                });
            }
        },"launcher-game-import").start();
    }

    private void chooseGameDirectory() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_GAME_DIRECTORY);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开文件夹选择器", Toast.LENGTH_LONG).show();
        }
    }

    private void onGameDirectorySelected(Uri uri, Intent result) {
        int flags = result.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            getContentResolver().takePersistableUriPermission(uri, flags);
        } catch (Exception ignored) {
            // The resolved local path is saved separately.
        }
        File directory = resolveLocalTree(uri);
        if (directory == null || !directory.isDirectory()) {
            Toast.makeText(this, "请选择设备本地或 SD 卡中的 Prototype 文件夹", Toast.LENGTH_LONG).show();
            renderPage(null);
            return;
        }
        prefs.edit().putString(PREF_GAME_DIRECTORY, directory.getAbsolutePath()).apply();
        refreshGameDirectory();
        renderPage(null);
        if (!isAppGame(directory) && !hasSharedAccess()) requestAccess();
    }

    private File resolveLocalTree(Uri uri) {
        if (!"com.android.externalstorage.documents".equals(uri.getAuthority())) return null;
        String id;
        try {
            id = DocumentsContract.getTreeDocumentId(uri);
        } catch (Exception e) {
            return null;
        }
        int colon = id.indexOf(':');
        if (colon <= 0) return null;
        String volume = id.substring(0, colon);
        String relative = id.substring(colon + 1).replace('\\', '/');
        if (relative.startsWith("/") || relative.contains("../") || relative.equals("..")) return null;
        File root = "primary".equalsIgnoreCase(volume) ? Environment.getExternalStorageDirectory() : externalVolumeRoot(volume);
        if (root == null) return null;
        try {
            File canonicalRoot = root.getCanonicalFile();
            File selected = new File(canonicalRoot, relative).getCanonicalFile();
            String prefix = canonicalRoot.getPath() + File.separator;
            if (!selected.getPath().equals(canonicalRoot.getPath()) && !selected.getPath().startsWith(prefix)) return null;
            return selected;
        } catch (IOException e) {
            return null;
        }
    }

    private File externalVolumeRoot(String volume) {
        File[] dirs = getExternalFilesDirs(null);
        if (dirs == null) return null;
        for (File dir : dirs) {
            if (dir == null) continue;
            try {
                String path = dir.getCanonicalPath();
                String marker = File.separator + "Android" + File.separator + "data" + File.separator;
                int at = path.indexOf(marker);
                if (at <= 0) continue;
                File root = new File(path.substring(0, at));
                if (root.getName().equalsIgnoreCase(volume)) return root;
            } catch (IOException ignored) {
                // Try the next mounted volume.
            }
        }
        return null;
    }

    private void chooseDriverPackage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_DRIVER);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_LONG).show();
        }
    }

    private void onDriverSelected(Uri uri) {
        if(importingArchive||isPreparingRadar())return;
        importingArchive=true;
        String name = displayName(uri);
        File staging = new File(getCacheDir(), "driver-import-pending");
        renderPage("正在扫描驱动压缩包…");
        new Thread(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("无法读取所选文件");
                List<LauncherArchive.DriverCandidate> candidates = MultiArchive.isPackage(name)
                        ? LauncherArchive.extractDriverArchive(input, staging)
                        : LauncherArchive.importDriverLibrary(input, name, staging);
                runOnUiThread(() -> {
                    if (isFinishing()) LauncherArchive.clearDriverLibraries(staging);
                    else showDriverCandidates(candidates, staging);
                });
            } catch (Exception e) {
                LauncherArchive.clearDriverLibraries(staging);
                runOnUiThread(() -> {
                    importingArchive=false;
                    if (isFinishing()) return;
                    Toast.makeText(this, "驱动导入失败：" + safeMessage(e), Toast.LENGTH_LONG).show();
                    renderPage(null);
                });
            }
        }, "launcher-driver-scan").start();
    }

    private void showDriverCandidates(List<LauncherArchive.DriverCandidate> candidates, File staging) {
        String[] labels = new String[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            LauncherArchive.DriverCandidate candidate = candidates.get(i);
            labels[i] = candidate.fileName + (candidate.preferred() ? "（Vulkan 驱动）" : "（ARM64 库）");
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle("选择主驱动库")
                .setItems(labels, (which, index) -> {
                    commitDriver(staging, candidates.get(index).fileName);
                })
                .setOnCancelListener(ignored -> {
                    importingArchive=false;
                    LauncherArchive.clearDriverLibraries(staging);
                    renderPage(null);
                });
        dialog.show();
    }

    private void commitDriver(File staging, String mainLibrary) {
        renderPage("正在安装驱动…");
        new Thread(() -> {
            String failure = null;
            try {
                File base = getExternalFilesDir(null);
                if (base == null) throw new IOException("应用存储不可用");
                File external = new File(base, "driver");
                File internal = new File(getFilesDir(), "driver");
                LauncherArchive.syncDriverLibraries(staging, external, mainLibrary);
                LauncherArchive.syncDriverLibraries(external, internal, mainLibrary);
                prefs.edit().putString(PREF_DRIVER_MAIN, mainLibrary).apply();
            } catch (Exception e) {
                failure = safeMessage(e);
            } finally {
                LauncherArchive.clearDriverLibraries(staging);
            }
            final String error = failure;
            runOnUiThread(() -> {
                importingArchive=false;
                if (isFinishing()) return;
                if (error == null) Toast.makeText(this, "已导入 " + mainLibrary + "；启动游戏后生效", Toast.LENGTH_LONG).show();
                else Toast.makeText(this, "驱动导入失败：" + error, Toast.LENGTH_LONG).show();
                renderPage(null);
            });
        }, "launcher-driver-install").start();
    }

    private void restoreSystemDriver() {
        File base = getExternalFilesDir(null);
        if (base != null) LauncherArchive.clearDriverLibraries(new File(base, "driver"));
        LauncherArchive.clearDriverLibraries(new File(getFilesDir(), "driver"));
        prefs.edit().remove(PREF_DRIVER_MAIN).apply();
        Toast.makeText(this, "已恢复系统默认驱动", Toast.LENGTH_SHORT).show();
        renderPage(null);
    }

    private void chooseSavePackage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_SAVE_IMPORT);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_LONG).show();
        }
    }

    private void createSavePackage() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, "Prototype-Saves.zip");
        try {
            startActivityForResult(intent, REQUEST_SAVE_ARCHIVE);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开保存位置选择器", Toast.LENGTH_LONG).show();
        }
    }

    private void chooseSingleSaveExport() {
        List<File> files = LauncherArchive.listSaveFiles(saveDocuments());
        if (files.isEmpty()) {
            Toast.makeText(this, "当前没有可导出的存档", Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[files.size()];
        for (int i = 0; i < files.size(); i++) {
            File file = files.get(i);
            String relative = saveDocuments().toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/');
            labels[i] = relative;
        }
        new AlertDialog.Builder(this).setTitle("选择要导出的存档")
                .setItems(labels, (dialog, index) -> {
                    pendingSaveExport = files.get(index);
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/octet-stream");
                    intent.putExtra(Intent.EXTRA_TITLE, pendingSaveExport.getName());
                    try {
                        startActivityForResult(intent, REQUEST_SAVE_EXPORT);
                    } catch (Exception e) {
                        pendingSaveExport = null;
                        Toast.makeText(this, "无法打开保存位置选择器", Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void onSavePackageSelected(Uri uri) {
        String name = displayName(uri);
        if (!MultiArchive.isPackage(name)) {
            new AlertDialog.Builder(this)
                    .setTitle("导入单个存档")
                    .setMessage("文件将复制到游戏存档目录；如果同名存档已存在，会被替换。")
                    .setNegativeButton("取消", (dialog, which) -> renderPage(null))
                    .setPositiveButton("导入", (dialog, which) -> importSaveFile(uri, name))
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("导入存档包")
                .setMessage("压缩包中的同名存档文件将替换当前文件，其他存档保留。建议先导出备份。")
                .setNegativeButton("取消", (dialog, which) -> renderPage(null))
                .setPositiveButton("导入", (dialog, which) -> importSavePackage(uri))
                .show();
    }

    private void importSaveFile(Uri uri, String name) {
        if(importingArchive||isPreparingRadar())return;
        importingArchive=true;
        renderPage("正在导入存档…");
        new Thread(() -> {
            String failure = null;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("无法读取所选文件");
                LauncherArchive.importSaveFile(input, name, saveDocuments());
            } catch (Exception e) {
                failure = safeMessage(e);
            }
            final String error = failure;
            runOnUiThread(() -> {
                importingArchive=false;
                if (isFinishing()) return;
                if (error == null) Toast.makeText(this, "已导入存档：" + name, Toast.LENGTH_LONG).show();
                else Toast.makeText(this, "存档导入失败：" + error, Toast.LENGTH_LONG).show();
                renderPage(null);
            });
        }, "launcher-save-file-import").start();
    }

    private void importSavePackage(Uri uri) {
        if(importingArchive||isPreparingRadar())return;
        importingArchive=true;
        File staging = new File(getCacheDir(), "save-import");
        renderPage("正在导入存档包…");
        new Thread(() -> {
            int count = -1;
            String failure = null;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("无法读取所选文件");
                count = LauncherArchive.importSavePackage(input, saveDocuments(), staging);
            } catch (Exception e) {
                failure = safeMessage(e);
            }
            final int imported = count;
            final String error = failure;
            runOnUiThread(() -> {
                importingArchive=false;
                if (isFinishing()) return;
                if (error == null) Toast.makeText(this, "已导入 " + imported + " 个存档文件", Toast.LENGTH_LONG).show();
                else Toast.makeText(this, "存档导入失败：" + error, Toast.LENGTH_LONG).show();
                renderPage(null);
            });
        }, "launcher-save-import").start();
    }

    private void onSavePackageExport(Uri uri) {
        renderPage("正在导出存档包…");
        new Thread(() -> {
            String failure = null;
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IOException("无法写入所选位置");
                LauncherArchive.exportSavePackage(saveDocuments(), output);
            } catch (Exception e) {
                failure = safeMessage(e);
            }
            final String error = failure;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (error == null) Toast.makeText(this, "存档包已导出", Toast.LENGTH_LONG).show();
                else Toast.makeText(this, "存档导出失败：" + error, Toast.LENGTH_LONG).show();
                renderPage(null);
            });
        }, "launcher-save-export").start();
    }

    private void onSaveSingleExport(Uri uri) {
        File source = pendingSaveExport;
        pendingSaveExport = null;
        if (source == null || !source.isFile()) {
            Toast.makeText(this, "待导出的存档已不可用", Toast.LENGTH_LONG).show();
            renderPage(null);
            return;
        }
        renderPage("正在导出存档…");
        new Thread(() -> {
            String failure = null;
            try (InputStream input = new java.io.BufferedInputStream(new FileInputStream(source));
                    OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IOException("无法写入所选位置");
                byte[] buffer = new byte[1 << 16];
                for (int n; (n = input.read(buffer)) != -1;) output.write(buffer, 0, n);
            } catch (Exception e) {
                failure = safeMessage(e);
            }
            final String error = failure;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (error == null) Toast.makeText(this, "存档已导出：" + source.getName(), Toast.LENGTH_LONG).show();
                else Toast.makeText(this, "存档导出失败：" + error, Toast.LENGTH_LONG).show();
                renderPage(null);
            });
        }, "launcher-save-file-export").start();
    }

    private String displayName(Uri uri) {
        try (android.database.Cursor cursor = getContentResolver().query(uri,
                new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {
            // Fall back to the URI's final segment.
        }
        String segment = uri.getLastPathSegment();
        return segment == null ? "import.zip" : segment;
    }

    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.isEmpty() ? e.getClass().getSimpleName() : message;
    }

    private int dp(float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    private TextView label(String value, float sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setIncludeFontPadding(true);
        return view;
    }

    private GradientDrawable shape(int fill, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(6));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private Button button(String title, boolean primary, View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTextColor(primary ? Color.WHITE : TEXT);
        button.setMinHeight(dp(44));
        button.setPadding(dp(16), dp(7), dp(16), dp(7));
        button.setBackground(shape(primary ? RED : SURFACE, primary ? RED : Color.rgb(74, 84, 75)));
        button.setOnClickListener(click);
        return button;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private void addDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(Color.rgb(57, 65, 59));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
        lp.topMargin = dp(16);
        lp.bottomMargin = dp(16);
        parent.addView(divider, lp);
    }

    private LinearLayout.LayoutParams margin(int width, int height, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height);
        lp.topMargin = dp(top);
        return lp;
    }

    private void renderPage(String notice) {
        if (isFinishing()) return;
        final int previousScrollY = pageScroll == null ? 0 : pageScroll.getScrollY();
        refreshing = true;
        refreshGameDirectory();
        LinearLayout page = column();
        page.setBackgroundColor(BACKGROUND);
        page.setPadding(dp(24), dp(18), dp(24), dp(18));

        LinearLayout header = row();
        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(getPackageName()));
        } catch (PackageManager.NameNotFoundException ignored) {
            icon.setBackground(shape(RED, 0));
        }
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        header.addView(icon, iconLp);
        LinearLayout brand = column();
        brand.setPadding(dp(12), 0, 0, 0);
        brand.addView(label("虐杀原形", 16, TEXT, true));
        brand.addView(label("Android 启动器", 12, MUTED, false));
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        Button exit = button("退出", false, v -> finish());
        header.addView(exit);
        page.addView(header);

        LinearLayout title = column();
        title.addView(label("启动器首页", 12, Color.rgb(224, 107, 114), true));
        TextView heading = label("游戏启动与文件管理", 25, TEXT, true);
        heading.setPadding(0, dp(3), 0, dp(4));
        title.addView(heading);
        title.addView(label("启动游戏，或管理游戏目录、图形驱动和存档。", 14, MUTED, false));
        LinearLayout.LayoutParams titleLp = margin(-1, -2, 20);
        page.addView(title, titleLp);

        addDivider(page);
        addDirectorySection(page, notice);

        boolean wide = getResources().getConfiguration().screenWidthDp >= 720
                && getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if (wide) {
            LinearLayout tools = row();
            LinearLayout driver = makeDriverSection();
            LinearLayout saves = makeSaveSection();
            LinearLayout.LayoutParams toolLp = new LinearLayout.LayoutParams(0, -2, 1);
            toolLp.rightMargin = dp(20);
            tools.addView(driver, toolLp);
            tools.addView(saves, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams toolsLp = margin(-1, -2, 4);
            page.addView(tools, toolsLp);
        } else {
            page.addView(makeDriverSection(), margin(-1, -2, 4));
            page.addView(makeSaveSection(), margin(-1, -2, 18));
        }

        addRadarSection(page);
        addSkipSection(page);
        addDivider(page);

        LinearLayout bottom = row();
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        Button recheck = button("重新检查", false, v -> {
            refreshGameDirectory();
            renderPage(currentMissing.isEmpty() ? "游戏文件验证通过。" : "游戏文件检查未通过。缺少：" + String.join(", ", currentMissing));
        });
        bottom.addView(recheck, margin(-2, -2, 0));
        Button launch = button("启动游戏", true, v -> launchGame());
        launch.setEnabled(isGameReady());
        if (!launch.isEnabled()) launch.setAlpha(0.5f);
        LinearLayout.LayoutParams launchLp = new LinearLayout.LayoutParams(-2, -2);
        launchLp.leftMargin = dp(8);
        bottom.addView(launch, launchLp);
        TextView status = label(isGameReady() ? "游戏目录已验证" : "选择并验证游戏目录后可启动",
                11, MUTED, false);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(0, -2, 1);
        statusLp.leftMargin = dp(12);
        bottom.addView(status, statusLp);
        page.addView(bottom);
        if (notice != null && !notice.isEmpty()) {
            TextView result = label(notice, 12, BLUE, false);
            result.setPadding(0, dp(6), 0, 0);
            page.addView(result);
        }

        LinearLayout footer = column();
        footer.setGravity(Gravity.RIGHT);
        TextView about = label("关于与支持  ↗", 13, YELLOW, true);
        about.setGravity(Gravity.RIGHT);
        about.setOnClickListener(v -> openSupport(this));
        footer.addView(about);
        TextView credit = label(CREDIT, 11, MUTED, false);
        credit.setGravity(Gravity.RIGHT);
        credit.setPadding(0, dp(2), 0, 0);
        footer.addView(credit);
        page.addView(footer, margin(-1, -2, 16));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        scroll.addView(page);
        // Restore after layout, before the first frame: checking files must not jump to the top.
        if (previousScrollY > 0) {
            scroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                    scroll.scrollTo(0, previousScrollY);
                    return true;
                }
            });
        }
        pageScroll = scroll;
        setContentView(scroll);
        if(isPreparingRadar()||importingArchive)disableLaunchActions(page);
        refreshing = false;
    }

    private void disableLaunchActions(View view){
        if(view instanceof Button||view instanceof Switch)view.setEnabled(false);
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)disableLaunchActions(group.getChildAt(i));
        }
    }

    private void addRadarSection(LinearLayout page) {
        addDivider(page);
        LinearLayout section=column();
        section.addView(label(RadarPositionConfig.TITLE,16,TEXT,true));
        section.addView(label(RadarPositionConfig.DESCRIPTION,12,MUTED,false),margin(-1,-2,5));
        final Button selected=button(RadarPositionConfig.choice(isPreparingRadar()?radarTask.mode():prefs.getInt(RadarPositionConfig.KEY,0))+"  ▾",false,null);
        selected.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(RadarPositionConfig.TITLE)
                .setSingleChoiceItems(RadarPositionConfig.CHOICES,
                        RadarPositionConfig.sanitizeIndex(prefs.getInt(RadarPositionConfig.KEY,0)),(dialog,which)->{
                            int index=RadarPositionConfig.sanitizeIndex(which);
                            dialog.dismiss();
                            selectRadarPosition(index);
                        })
                .setNegativeButton("取消",null).show());
        section.addView(selected,margin(-2,-2,8));
        section.addView(label(RadarPositionConfig.FILE_NOTICE,11,MUTED,false),margin(-1,-2,6));
        String status=currentGameDirectory!=null&&currentGameDirectory.equals(radarStatusDirectory)?radarStatus:
                "选择位置后立即应用，完成后即可启动游戏。";
        radarProgress=label(status,11,BLUE,false);
        section.addView(radarProgress,margin(-1,-2,6));
        page.addView(section,margin(-1,-2,4));
    }

    private void addDirectorySection(LinearLayout page, String notice) {
        LinearLayout section = column();
        LinearLayout titleRow = row();
        LinearLayout copy = column();
        copy.addView(label("游戏文件目录", 16, TEXT, true));
        copy.addView(label("可以选择已放置好的 Prototype 文件夹，也可以指定其他本地目录。", 12, MUTED, false));
        titleRow.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        boolean ready = isGameReady();
        titleRow.addView(label(ready ? "已验证" : currentGameDirectory == null ? "未选择" : "文件缺失",
                12, ready ? BLUE : YELLOW, true));
        section.addView(titleRow);

        LinearLayout pathLine = row();
        pathLine.setBackground(shape(SURFACE, 0));
        pathLine.setPadding(dp(14), dp(9), dp(10), dp(9));
        TextView path = label(currentGameDirectory == null ? "尚未选择游戏文件夹" : currentGameDirectory.getAbsolutePath(),
                12, MUTED, false);
        path.setMaxLines(3);
        pathLine.addView(path, new LinearLayout.LayoutParams(0, -2, 1));
        Button choose = button("更换游戏文件夹", false, v -> chooseGameDirectory());
        LinearLayout.LayoutParams chooseLp = new LinearLayout.LayoutParams(-2, -2);
        chooseLp.leftMargin = dp(8);
        pathLine.addView(choose, chooseLp);
        section.addView(pathLine, margin(-1, -2, 12));
        LinearLayout importLine=row();
        LinearLayout importCopy=column();
        importCopy.addView(label("导入位置",12,TEXT,true));
        TextView destination=label(gameImportTarget().getAbsolutePath(),12,MUTED,false);
        destination.setMaxLines(3);importCopy.addView(destination);
        importLine.addView(importCopy,new LinearLayout.LayoutParams(0,-2,1));
        importLine.addView(button("更改",false,v->chooseGameImportParent()),margin(-2,-2,0));
        section.addView(importLine,margin(-1,-2,4));
        section.addView(label("选择父文件夹，自动识别压缩包中的游戏并整理到 Prototype。",11,MUTED,false),margin(-1,-2,3));
        section.addView(button("导入游戏压缩包",false,v->chooseGamePackage()),margin(-2,-2,8));
        section.addView(label("游戏、驱动和存档包均支持 ZIP / 7z / RAR；暂不支持加密和分卷包。",11,MUTED,false),margin(-1,-2,5));
        importProgress=label(importStatus==null?"也可以直接选择已有的游戏文件夹。":importStatus,11,BLUE,false);
        importProgress.setMaxLines(4);
        section.addView(importProgress,margin(-1,-2,5));

        TextView caution = label("为减少兼容问题，尽量避免将游戏放在含中文字符的路径中。", 12, YELLOW, false);
        caution.setPadding(0, dp(6), 0, dp(6));
        section.addView(caution);
        section.addView(label("需要包含：prototypeenginef.dll、proto_uv.dat、核心 .rcf / .p3d 文件，以及 art、audio、scripts 文件夹。",
                12, MUTED, false));
        if (currentGameDirectory != null && !currentMissing.isEmpty()) {
            TextView missing = label("缺少文件：" + String.join(", ", currentMissing), 12,
                    Color.rgb(224, 107, 114), true);
            missing.setPadding(0, dp(7), 0, 0);
            section.addView(missing);
        }
        if (currentGameDirectory != null && !isAppGame(currentGameDirectory) && !hasSharedAccess()) {
            section.addView(button("授权文件访问", false, v -> requestAccess()), margin(-2, -2, 8));
        }
        if (notice != null && notice.startsWith("游戏文件检查未通过")) {
            TextView warning = label(notice, 12, Color.rgb(224, 107, 114), false);
            warning.setPadding(0, dp(7), 0, 0);
            section.addView(warning);
        }
        page.addView(section);
    }

    private LinearLayout makeDriverSection() {
        LinearLayout section = column();
        addDivider(section);
        section.addView(label("自定义图形驱动", 16, TEXT, true));
        section.addView(label(driverStatus(), 11, MUTED, false));
        TextView description = label("可扫描 ZIP / 7z / RAR 中的 ARM64 驱动库，也可导入单个 .so。", 12, MUTED, false);
        description.setPadding(0, dp(5), 0, 0);
        section.addView(description);
        LinearLayout buttons = row();
        buttons.addView(button("导入驱动压缩包", false, v -> chooseDriverPackage()));
        Button reset = button("恢复系统默认驱动", false, v -> restoreSystemDriver());
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(-2, -2);
        resetLp.leftMargin = dp(8);
        buttons.addView(reset, resetLp);
        section.addView(buttons, margin(-1, -2, 10));
        return section;
    }

    private LinearLayout makeSaveSection() {
        LinearLayout section = column();
        addDivider(section);
        section.addView(label("存档管理", 16, TEXT, true));
        section.addView(label("导入单个存档或 ZIP / 7z / RAR 存档包；可导出 ZIP 备份。", 12, MUTED, false));
        boolean narrow = getResources().getConfiguration().screenWidthDp < 520;
        LinearLayout buttons = narrow ? column() : row();
        Button importSave = button("导入存档或 ZIP", false, v -> chooseSavePackage());
        Button exportSave = button("导出单个存档", false, v -> chooseSingleSaveExport());
        Button exportZip = button("导出全部 ZIP", false, v -> createSavePackage());
        if (narrow) {
            section.addView(importSave, margin(-1, -2, 8));
            section.addView(exportSave, margin(-1, -2, 8));
            section.addView(exportZip, margin(-1, -2, 8));
        } else {
            buttons.addView(importSave);
            LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(-2, -2);
            exportLp.leftMargin = dp(8);
            buttons.addView(exportSave, exportLp);
            LinearLayout.LayoutParams zipLp = new LinearLayout.LayoutParams(-2, -2);
            zipLp.leftMargin = dp(8);
            buttons.addView(exportZip, zipLp);
            section.addView(buttons, margin(-1, -2, 10));
        }
        return section;
    }

    private void addSkipSection(LinearLayout page) {
        addDivider(page);
        LinearLayout row = row();
        LinearLayout description = column();
        description.addView(label("跳过启动页面", 14, TEXT, true));
        description.addView(label("开启后，之后每次打开 APK 都直接进入游戏；可在游戏内“启动器设置”中关闭。",
                12, MUTED, false));
        row.addView(description, new LinearLayout.LayoutParams(0, -2, 1));
        Switch toggle = new Switch(this);
        toggle.setTextOff("关闭");
        toggle.setTextOn("开启");
        toggle.setChecked(prefs.getInt(PREF_SKIP_LAUNCH, 0) != 0);
        toggle.setThumbTintList(new ColorStateList(new int[][] {{android.R.attr.state_checked}, {}},
                new int[] {Color.WHITE, Color.rgb(225, 228, 223)}));
        toggle.setTrackTintList(new ColorStateList(new int[][] {{android.R.attr.state_checked}, {}},
                new int[] {RED, Color.rgb(69, 75, 70)}));
        toggle.setOnCheckedChangeListener((button, checked) -> prefs.edit().putInt(PREF_SKIP_LAUNCH, checked ? 1 : 0).apply());
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(-2, -2);
        toggleLp.leftMargin = dp(16);
        row.addView(toggle, toggleLp);
        page.addView(row);
    }

}
