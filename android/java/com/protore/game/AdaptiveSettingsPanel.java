package com.protore.game;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Settings presentation only. The owning controls retain preference indices and apply every change. */
final class AdaptiveSettingsPanel {
    interface Option {
        String key();
        String label();
        String[] choices();
        int index();
        boolean needsRestart();
    }
    interface Host {
        Option[] general();
        Option[] touch();
        void change(Option option, int index);
        void close();
        void restart();
        void editLayout();
        void support();
        boolean restartNeeded();
        String credit();
    }
    private static final String[][] KEYS = {
        {"render_height", "texture_skip_mips", "output_gamma", "fps_limit", "battery_saver", AudioBufferConfig.KEY},
        {"lsfg_multiplier", "lsfg_performance", "lsfg_flow", "lsfg_dll"},
        {"ui_cam", "ui_invert", "ui_auto_camera_restore", "ui_camera_restore_seconds",
            "ui_drag_slop", "ui_wheel_gain", "ui_stick_mode", "ui_stick_deadzone",
            "ui_sprint_threshold_v2", "ui_edge_sprint_haptic", "ui_edge_sprint_haptic_strength",
            "ui_vibrate", "ui_scale", "ui_opacity", "ui_pad_hide", "ui_power_buttons"},
        {"ui_auto_hide_seconds", "ui_hide_mode_button", "ui_fps", SetupActivity.PREF_SKIP_LAUNCH, StartupLogoConfig.KEY}
    };
    private static final String[] TITLES = {"画面与性能", "帧生成", "触控设置", "界面显示", "作弊功能"};
    private static final int TOUCH_COLUMN_SPLIT = 9;
    private static final int BG = 0xff151416, FIELD = 0xff252123, LINE = 0xff42393c,
            TEXT = 0xfff5f1ed, MUTED = 0xffc1b6b2, ACCENT = 0xffdf5948, YELLOW = 0xfff8d866;
    private static final int CLOSE = 100, SUPPORT = 101, RESTART = 102, EDIT = 103, OPTION = 104;
    private static final int CHEAT = 200, STAGE = 210, CONFIRM = 211, CANCEL = 212;
    private static final int RUNTIME = 400, RUNTIME_DEFAULT = 500;
    final RectF bounds = new RectF(), content = new RectF(), footer = new RectF(), close = new RectF(),
            support = new RectF(), restart = new RectF(), popupBounds = new RectF(), popupBody = new RectF(),
            edit = new RectF(), touchToolbar = new RectF();
    final RectF[] tabs = {new RectF(), new RectF(), new RectF(), new RectF(), new RectF()};
    final List<Hit> hits = new ArrayList<>(), popupHits = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Host host;
    private final float u;
    private float font = 1, scroll, maxScroll, popupScroll, popupMaxScroll;
    private float lastW = -1, lastH = -1, lastFont = -1, headerBottom;
    private int category, pointer = -1, gesture;
    private float downX, downY, initialScroll;
    private Hit downHit;
    private Option popup;
    private boolean sidebar, dual, compact, cancelled;
    private String[] creditLines = {};
    private CheatBridge.State cheatState;
    private int confirmAction, pendingCheat, completedCheat, powerStage;
    private String cheatNotice = "倍率和开关仅本次运行有效；跳跃调整从下次起跳生效";
    private final RuntimeOption[] runtimeOptions = new RuntimeOption[20];
    private final class RuntimeOption implements Option {
        final int action,min,step;
        final String[] values;
        RuntimeOption(int action) {
            this.action=action;min=action==CheatState.TIME?20:50;step=action==CheatState.TIME?10:25;
            int max=action==CheatState.TIME?300:500;values=new String[(max-min)/step+1];
            for(int i=0;i<values.length;i++)values[i]=String.format(Locale.ROOT,"%.2f 倍",(min+i*step)/100f);
        }
        public String key(){return "cheat_runtime_"+action;}
        public String label(){return cheatTitle(action);}
        public String[] choices(){return values;}
        public int index(){return ((cheatState==null?100:cheatState.percent(action))-min)/step;}
        public boolean needsRestart(){return false;}
        int value(int index){return min+Math.max(0,Math.min(values.length-1,index))*step;}
    }
    private final Option stageOption = new Option() {
        public String key() { return "cheat_power_stage"; }
        public String label() { return "解锁到哪个阶段"; }
        public String[] choices() { return new String[]{"阶段 1","阶段 2","阶段 3","阶段 4","阶段 5","阶段 6","阶段 7","阶段 8","阶段 9","阶段 10"}; }
        public int index() { return powerStage; }
        public boolean needsRestart() { return false; }
    };

    static final class Hit {
        final int action;
        final Option option;
        final RectF rect, field;
        final boolean slider;
        Hit(int action, Option option, RectF rect, RectF field, boolean slider) {
            this.action = action; this.option = option; this.rect = rect; this.field = field; this.slider = slider;
        }
    }

    AdaptiveSettingsPanel(float density, Host host) {
        this.u = Math.max(.5f, density); this.host = host;
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setLetterSpacing(0);
        for(int i=0;i<runtimeOptions.length;i++)if(CheatState.isRate(i))runtimeOptions[i]=new RuntimeOption(i);
    }
    int category() { return category; }
    void selectCategory(int value) {
        category = Math.max(0, Math.min(TITLES.length-1, value)); scroll = 0; popup = null; confirmAction=0; cancelGesture();
    }
    boolean back() {
        cancelGesture();
        if (confirmAction!=0) { confirmAction=0; return true; }
        if (popup == null) return false;
        popup = null; popupScroll = 0; return true;
    }
    void cancelGesture() { pointer = -1; gesture = 0; downHit = null; cancelled = false; }

    private Option find(String key) {
        for (Option option : host.general()) if (key.equals(option.key())) return option;
        for (Option option : host.touch()) if (key.equals(option.key())) return option;
        throw new IllegalStateException("Setting missing: " + key);
    }
    private float size(float dp) { return dp * u * font; }
    private void textStyle(float dp, int color, Paint.Align align) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(color); paint.setTextSize(size(dp)); paint.setTextAlign(align);
    }
    private void box(Canvas c, RectF r, int color, boolean outline) {
        paint.setColor(color); paint.setStyle(outline ? Paint.Style.STROKE : Paint.Style.FILL);
        paint.setStrokeWidth(u); c.drawRoundRect(r, 5 * u, 5 * u, paint); paint.setStyle(Paint.Style.FILL);
    }
    private void label(Canvas c, String value, RectF rect, float dp, int color) {
        textStyle(dp, color, Paint.Align.CENTER);
        List<String> lines = wrap(value, Math.max(u, rect.width() - 12 * u));
        float lineH = size(dp) * 1.3f, y = rect.centerY() - (lines.size() - 1) * lineH / 2 + size(dp) * .35f;
        for (String line : lines) { c.drawText(line, rect.centerX(), y, paint); y += lineH; }
    }
    private void chromeLabel(Canvas c, String value, RectF rect, float dp, int color) {
        float saved = font;
        font = Math.min(font, 1.35f);
        label(c, value, rect, dp, color);
        font = saved;
    }
    private List<String> wrap(String value, float width) {
        List<String> result = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (int offset = 0; offset < value.length();) {
            int end = value.offsetByCodePoints(offset, 1);
            String ch = value.substring(offset, end);
            if (line.length() > 0 && paint.measureText(line.toString() + ch) > width) {
                result.add(line.toString()); line.setLength(0);
            }
            line.append(ch); offset = end;
        }
        if (line.length() > 0) result.add(line.toString());
        if (result.isEmpty()) result.add("");
        return result;
    }
    private float lines(Canvas c, String value, float x, float top, float width, float dp, int color) {
        textStyle(dp, color, Paint.Align.LEFT);
        List<String> wrapped = wrap(value, Math.max(u, width));
        float lineH = size(dp) * 1.35f;
        if (c != null) for (int i = 0; i < wrapped.size(); i++)
            c.drawText(wrapped.get(i), x, top + size(dp) + i * lineH, paint);
        return lineH * wrapped.size();
    }

    void draw(Canvas c, int w, int h, float fontScale, float[] safe) {
        font = Math.max(1, Math.min(2, fontScale));
        if (lastW != w || lastH != h || lastFont != font) {
            scroll = 0; popup = null; cancelGesture(); lastW = w; lastH = h; lastFont = font;
        }
        float left = Math.max(8 * u, safe[0]), top = Math.max(8 * u, safe[1]);
        float right = w - Math.max(8 * u, safe[2]), bottom = h - Math.max(8 * u, safe[3]);
        float pw = Math.min(right - left, 980 * u), ph = Math.min(bottom - top, 550 * u);
        float bx = (left + right - pw) / 2, by = (top + bottom - ph) / 2;
        bounds.set(bx, by, bx + pw, by + ph);
        // The approved tablet settings layout is the only settings layout on every device.
        sidebar = true;
        dual = true;
        compact = false;
        float pad = 18 * u, headerH = (compact ? 48 : 64) * u;
        headerBottom = bounds.top + headerH;
        float creditFont = compact ? 10 : 12;
        textStyle(creditFont, MUTED, Paint.Align.LEFT);
        float creditWidth = pw - 2 * pad - (host.restartNeeded() ? 100 * u : 0);
        creditLines = wrap(host.credit(), creditWidth).toArray(new String[0]);
        float footH = Math.max((compact ? 34 : 44) * u,
                creditLines.length * size(creditFont) * 1.35f + (compact ? 8 : 12) * u);
        footer.set(bounds.left, bounds.bottom - footH, bounds.right, bounds.bottom);
        float contentLeft = bounds.left + (sidebar ? 142 * u : 0);
        content.set(contentLeft + pad, headerBottom + (sidebar ? 0 : 44 * u), bounds.right - pad, footer.top);
        close.set(bounds.right - pad - 84 * u, bounds.top + (headerH - 44 * u) / 2,
                bounds.right - pad, bounds.top + (headerH + 44 * u) / 2);
        support.set(close.left - 116 * u, close.top, close.left - 8 * u, close.bottom);
        restart.setEmpty(); edit.setEmpty(); touchToolbar.setEmpty(); hits.clear();
        c.drawColor(0xb0000000); box(c, bounds, BG, false); box(c, bounds, LINE, true);
        paint.setColor(ACCENT); paint.setStrokeWidth(2 * u);
        c.drawLine(bounds.left, bounds.top, bounds.right, bounds.top, paint);
        float savedFont = font;
        font = Math.min(font, 1.35f);
        textStyle(compact ? 18 : 22, TEXT, Paint.Align.LEFT);
        c.drawText("设置", bounds.left + pad, bounds.top + headerH / 2 + size(compact ? 18 : 22) * .35f, paint);
        font = savedFont;
        box(c, close, FIELD, false); box(c, close, 0xff715b5d, true); chromeLabel(c, "关闭", close, 15, TEXT);
        chromeLabel(c, "关于与支持", support, 13, YELLOW);
        hits.add(new Hit(CLOSE, null, close, close, false)); hits.add(new Hit(SUPPORT, null, support, support, false));
        drawTabs(c);
        if (category == 2) drawTouchToolbar(c);
        if (category == 4) drawCheatToolbar(c);
        int save = c.save(); c.clipRect(content);
        float end;
        if (category == 4) {
            float column=(content.width()-24*u)/2;
            float y=content.top-scroll;
            float leftY=drawCheatHeading(c,"战斗与时间",content.left,y,column);
            float rightY=drawCheatHeading(c,"移动与跳跃",content.left+column+24*u,y,column);
            float runtimeEnd=Math.max(drawCheatColumn(c,new int[]{1,13,14,16,17,7},content.left,leftY,column),
                    drawCheatColumn(c,new int[]{8,9,10,11,12,18,19},content.left+column+24*u,rightY,column));
            float progressY=drawCheatHeading(c,"解锁与进度",content.left,runtimeEnd+14*u,content.width());
            end=Math.max(drawCheatColumn(c,new int[]{2,3},content.left,progressY,column),
                    drawCheatColumn(c,new int[]{4,5,6},content.left+column+24*u,progressY,column));
        } else if (category == 2) {
            float column = (content.width() - 28 * u) / 2;
            end = Math.max(drawTouchColumn(c, "视角与摇杆", 0, TOUCH_COLUMN_SPLIT,
                            content.left, content.top - scroll, column),
                    drawTouchColumn(c, "震动与按键", TOUCH_COLUMN_SPLIT, KEYS[2].length,
                            content.left + column + 28 * u, content.top - scroll, column));
        } else if (dual && category < 2) {
            float column = (content.width() - 26 * u) / 2;
            end = Math.max(drawGroup(c, 0, content.left, content.top - scroll, column, true),
                    drawGroup(c, 1, content.left + column + 26 * u, content.top - scroll, column, true));
        } else end = drawGroup(c, category, content.left, content.top - scroll, content.width(), !compact);
        maxScroll = Math.max(0, end + scroll + 10 * u - content.bottom);
        scroll = Math.min(scroll, maxScroll);
        c.restoreToCount(save);
        paint.setColor(LINE); paint.setStrokeWidth(u); c.drawLine(bounds.left, footer.top, bounds.right, footer.top, paint);
        textStyle(creditFont, MUTED, Paint.Align.LEFT);
        float cy = footer.centerY() - creditLines.length * size(creditFont) * 1.35f / 2 + size(creditFont);
        for (String line : creditLines) { c.drawText(line, bounds.left + pad, cy, paint); cy += size(creditFont) * 1.35f; }
        if (host.restartNeeded()) {
            restart.set(bounds.right - pad - 88 * u, footer.centerY() - 22 * u, bounds.right - pad, footer.centerY() + 22 * u);
            box(c, restart, 0xff4b2723, false); label(c, "重启游戏", restart, 13, TEXT);
            hits.add(new Hit(RESTART, null, restart, restart, false));
        }
        if (maxScroll > 0) {
            float track = content.height(), thumb = Math.max(24 * u, track * track / (track + maxScroll));
            float y = content.top + (track - thumb) * scroll / maxScroll;
            box(c, new RectF(bounds.right - 6 * u, y, bounds.right - 3 * u, y + thumb), 0xff806769, false);
        }
        if (popup != null) drawPopup(c);
        if (confirmAction!=0) drawCheatConfirmation(c);
    }

    private void drawTabs(Canvas c) {
        int count = dual ? 4 : 5, visible = 0;
        for (int i = 0; i < TITLES.length; i++) {
            tabs[i].setEmpty();
            if (dual && i == 1) continue;
            RectF r = tabs[i];
            if (sidebar) r.set(bounds.left + 10 * u, headerBottom + 16 * u + visible * 54 * u,
                    bounds.left + 132 * u, headerBottom + 64 * u + visible * 54 * u);
            else {
                float tabW = (bounds.width() - 24 * u) / count;
                r.set(bounds.left + 12 * u + visible * tabW, headerBottom,
                        bounds.left + 12 * u + (visible + 1) * tabW, headerBottom + 44 * u);
            }
            boolean active = dual && category < 2 ? i == 0 : i == category;
            if (active) {
                box(c, r, 0xff3d2220, false); paint.setColor(ACCENT); paint.setStrokeWidth(3 * u);
                if (sidebar) c.drawLine(r.left, r.top, r.left, r.bottom, paint);
                else c.drawLine(r.left, r.bottom, r.right, r.bottom, paint);
            }
            String title = i == 0 ? (dual ? "画面与性能" : "画面") : i == 1 ? "插帧" : i == 2 ? "触控" : i==3 ? "界面" : "作弊功能";
            chromeLabel(c, title, r, 15, active ? TEXT : MUTED);
            hits.add(new Hit(i, null, r, r, false)); visible++;
        }
    }
    private String cheatTitle(int action) {
        switch(action) {
            case 1:return "角色无敌";case 2:return "增加 30,000 EP";case 3:return "解锁招式 / 能力";
            case 4:return "解锁全部记忆之网";case 5:return "解锁全部事件";case 6:return "完成当前任务";
            case 7:return "游戏时间倍率";case 8:return "玩家移动速度";case 9:return "跳跃高度";
            case 10:return "跳跃距离";case 11:return "蹬墙跳高度";case 12:return "蹬墙跳距离";
            case 13:return "无限弹药";case 14:return "一击必杀";case 16:return "无限蓝（毁灭能量）";
            case 17:return "攻击速度";case 18:return "滑翔速度";case 19:return "坠落速度";
            default:return "恢复运行参数";
        }
    }
    private String cheatDescription(int action) {
        switch(action) {
            case 1:return "阻止主角受到普通伤害；关闭后恢复";
            case 2:return "增加进化点，用于购买升级";
            case 3:return "按原版 Power Mission 阶段解锁";
            case 4:return "调用原生记忆之网解锁功能";
            case 5:return "开放原生事件列表";
            case 6:return "发送原生任务完成事件；可能跳过流程";
            case 7:return "整个游戏世界的时间快慢";
            case 8:return "调整步行、跑步、冲刺与爬墙移动";
            case 9:return "调整普通跳跃与蓄力跳的高度";
            case 10:return "调整起跳后的水平移动距离";
            case 11:return "调整向上蹬墙与离墙跳的高度";
            case 12:return "调整离墙跳的水平距离";
            case 13:return "玩家武器不消耗弹药，敌人保持原样";
            case 14:return "大幅增强玩家命中的伤害，保留剧情保护";
            case 16:return "大招不扣蓝，蓝不足也能用；不补血";
            case 17:return "攻击前摇与出招时的动画速度";
            case 18:return "滑翔时的水平速度，保留原有升降";
            case 19:return "下落时的向下速度，保留起跳上升";
            default:return "恢复新增倍率并关闭新增战斗开关";
        }
    }
    private float drawCheatHeading(Canvas c,String text,float x,float y,float width) {
        paint.setStyle(Paint.Style.FILL);paint.setColor(ACCENT);
        c.drawRect(new RectF(x,y+7*u,x+3*u,y+23*u),paint);
        return y+lines(c,text,x+11*u,y+2*u,width-11*u,16,TEXT)+10*u;
    }
    private void drawCheatToolbar(Canvas c) {
        cheatState=CheatBridge.state();
        if(pendingCheat>0 && cheatState.serial==pendingCheat) {
            cheatNotice=cheatState.result==0 ? (completedCheat==1 ?
                    (cheatState.requested==1?(cheatState.active==1?"无敌保护已生效":"正在等待角色保护生效"):"无敌已关闭"):
                    completedCheat==CheatState.RESET?"新增运行参数已恢复默认":
                    completedCheat==CheatState.BLUE?(cheatState.blue==1?"无限蓝已开启：大招无消耗，蓝不足也能使用":"无限蓝已关闭"):
                    completedCheat>=CheatState.TIME?"参数已更新，请返回游戏体验；跳跃调整从下次起跳生效":
                    "操作已执行，请返回游戏查看结果") : CheatBridge.error(cheatState.result);
            pendingCheat=0;
        }
        float statusW=Math.min(150*u,content.width()*.48f);
        RectF badge=new RectF(content.right-statusW,content.top+5*u,content.right,content.top+37*u);
        box(c,badge,cheatState.loaded==1?0xff3d2220:FIELD,false);
        label(c,cheatState.status(),badge,12,cheatState.loaded==1?YELLOW:MUTED);
        lines(c,"游戏内辅助",content.left,content.top+9*u,content.width()-statusW-10*u,15,TEXT);
        RectF reset=new RectF(content.right-132*u,content.top+43*u,content.right,content.top+79*u);
        boolean resetEnabled=cheatState.available(CheatState.RESET)&&pendingCheat==0;
        box(c,reset,resetEnabled?0xff4b2723:FIELD,false);label(c,"恢复运行参数",reset,11,resetEnabled?TEXT:MUTED);
        hits.add(new Hit(RUNTIME+CheatState.RESET,null,reset,reset,false));
        float height=lines(c,cheatNotice,content.left,content.top+43*u,content.width()-144*u,11,MUTED);
        content.top+=49*u+Math.max(36*u,height);
    }
    private float drawCheatColumn(Canvas c,int[] actions,float x,float y,float width) {
        for(int action:actions) {
            float titleH=lines(null,cheatTitle(action),0,0,width-24*u,16,TEXT);
            float descH=lines(null,cheatDescription(action),0,0,width-24*u,11,MUTED);
            float extra=action==3?40*u:0;
            float height=titleH+descH+68*u+extra;
            RectF card=new RectF(x,y+8*u,x+width,y+height);
            box(c,card,0xff211b1e,false);box(c,card,LINE,true);
            lines(c,cheatTitle(action),x+12*u,card.top+10*u,width-24*u,16,TEXT);
            lines(c,cheatDescription(action),x+12*u,card.top+15*u+titleH,width-24*u,11,MUTED);
            if(action==3) {
                RectF stage=new RectF(x+12*u,card.bottom-86*u,x+width-12*u,card.bottom-48*u);
                box(c,stage,FIELD,false);label(c,stageOption.choices()[powerStage]+"  ▾",stage,13,TEXT);
                hits.add(new Hit(STAGE,stageOption,stage,stage,false));
            }
            RectF button=new RectF(x+12*u,card.bottom-45*u,x+width-12*u,card.bottom-8*u);
            boolean available=cheatState.available(action), busy=pendingCheat>0;
            box(c,button,available&&!busy?0xff4b2723:FIELD,false);
            if(CheatState.isRate(action)) {
                RuntimeOption option=runtimeOptions[action];
                RectF field=new RectF(button.left,button.top,button.right-64*u,button.bottom);
                RectF reset=new RectF(field.right+8*u,button.top,button.right,button.bottom);
                box(c,reset,FIELD,false);label(c,"默认",reset,11,available&&!busy?TEXT:MUTED);
                label(c,busy?"正在执行…":option.choices()[option.index()]+" ▾",field,13,available&&!busy?TEXT:MUTED);
                hits.add(new Hit(RUNTIME+action,option,field,field,false));
                hits.add(new Hit(RUNTIME_DEFAULT+action,null,reset,reset,false));
                y=card.bottom+5*u;continue;
            }
            String value=action==1?(cheatState.requested==1?"关闭无敌":"开启无敌"):action==2?"增加 EP":action==3?"解锁所选阶段":action==6?"完成任务":
                    action==CheatState.AMMO||action==CheatState.ONE_HIT||action==CheatState.BLUE?(cheatState.enabled(action)?"已开启":"已关闭"):"解锁";
            if(action==1 && cheatState.active==1)value="保护已生效";
            else if(action==1 && cheatState.requested==1)value="等待保护生效";
            if(action==1 || action==CheatState.AMMO || action==CheatState.ONE_HIT || action==CheatState.BLUE) {
                RectF track=new RectF(button.right-57*u,button.centerY()-12*u,button.right-13*u,button.centerY()+12*u);
                paint.setStyle(Paint.Style.FILL);paint.setColor(cheatState.enabled(action)?ACCENT:0xff665b5d);
                c.drawRoundRect(track,12*u,12*u,paint);paint.setColor(TEXT);
                c.drawCircle(track.left+(cheatState.enabled(action)?32:12)*u,track.centerY(),8*u,paint);
                label(c,busy?"正在执行…":value,new RectF(button.left,button.top,track.left-5*u,button.bottom),12,available?TEXT:MUTED);
            } else label(c,busy?"正在执行…":value,button,13,available&&!busy?TEXT:MUTED);
            hits.add(new Hit((action>=CheatState.TIME?RUNTIME:CHEAT)+action,null,button,button,false));
            y=card.bottom+5*u;
        }
        return y;
    }
    private void drawCheatConfirmation(Canvas c) {
        c.drawColor(0xbb000000);popupHits.clear();
        float width=Math.min(430*u,bounds.width()-24*u),pad=18*u;
        String warning=cheatTitle(confirmAction)+"可能改变当前游戏进度，并随游戏保存。确认执行吗？";
        float textH=lines(null,warning,0,0,width-pad*2,15,TEXT);
        float height=Math.min(bounds.height()-16*u,textH+120*u);
        popupBounds.set(bounds.centerX()-width/2,bounds.centerY()-height/2,bounds.centerX()+width/2,bounds.centerY()+height/2);
        box(c,popupBounds,BG,false);box(c,popupBounds,LINE,true);
        lines(c,"确认作弊操作",popupBounds.left+pad,popupBounds.top+pad,width-pad*2,18,YELLOW);
        lines(c,warning,popupBounds.left+pad,popupBounds.top+52*u,width-pad*2,15,TEXT);
        float half=(width-3*pad)/2;
        RectF cancel=new RectF(popupBounds.left+pad,popupBounds.bottom-52*u,popupBounds.left+pad+half,popupBounds.bottom-12*u);
        RectF confirm=new RectF(cancel.right+pad,cancel.top,popupBounds.right-pad,cancel.bottom);
        box(c,cancel,FIELD,false);label(c,"取消",cancel,14,TEXT);
        box(c,confirm,0xff6c2d26,false);label(c,"确认执行",confirm,14,TEXT);
        popupHits.add(new Hit(CANCEL,null,cancel,cancel,false));popupHits.add(new Hit(CONFIRM,null,confirm,confirm,false));
    }
    private void executeCheat(int action) {
        submitCheat(action,action==1?(cheatState.requested==1?0:1):action==3?powerStage+1:0);
    }
    private void submitCheat(int action,int value) {
        int result=CheatBridge.request(action,value);
        if(result>0){pendingCheat=result;completedCheat=action;cheatNotice="请求已提交，等待游戏处理…";}
        else cheatNotice=CheatBridge.error(result);
    }
    private void drawTouchToolbar(Canvas c) {
        float width = Math.min(content.width(), 188 * u * font);
        float textH = lines(null, "编辑触控布局", 0, 0, width - 24 * u, 16, TEXT);
        float height = Math.max(44 * u, textH + 14 * u);
        touchToolbar.set(content.left, content.top, content.right, content.top + height + 20 * u);
        edit.set(content.left, content.top + 10 * u, content.left + width, content.top + height + 10 * u);
        box(c, edit, 0xff4b2723, false); box(c, edit, 0xff915b51, true);
        label(c, "编辑触控布局", edit, 16, TEXT);
        float remaining = content.right - edit.right - 14 * u;
        if (remaining >= 220 * u * font)
            lines(c, "调整按键位置、大小和显示方式", edit.right + 14 * u,
                    edit.centerY() - size(12) * .65f, remaining, 12, MUTED);
        paint.setColor(LINE); paint.setStrokeWidth(u);
        c.drawLine(content.left, touchToolbar.bottom, content.right, touchToolbar.bottom, paint);
        hits.add(new Hit(EDIT, null, edit, edit, false));
        content.top = touchToolbar.bottom;
    }

    private float drawTouchColumn(Canvas c, String heading, int first, int last, float x, float y, float width) {
        y += 10 * u;
        paint.setColor(ACCENT); paint.setStyle(Paint.Style.FILL);
        c.drawRect(new RectF(x, y + 4 * u, x + 3 * u, y + 18 * u), paint);
        y += lines(c, heading, x + 10 * u, y, width - 10 * u, compact ? 15 : 17, TEXT) + (compact ? 4 : 6) * u;
        return drawRows(c, 2, first, last, x, y, width);
    }
    private String title(Option option) {
        switch (option.key()) {
            case "texture_skip_mips": return "纹理质量";
            case "output_gamma": return "伽马值";
            case "ui_sprint_threshold_v2": return "边缘冲刺阈值";
            default: return option.label();
        }
    }
    private String description(Option option) {
        switch (option.key()) {
            case "lsfg_dll": return "帧生成所需文件";
            case "lsfg_flow": return "用于插帧计算 · 重启生效";
            case AudioBufferConfig.KEY: return "减小缓冲可降低排队延迟；断音时选原版 · 重启生效";
            case "ui_auto_hide_seconds": return "不触屏时渐隐；手柄输入不会唤醒";
            case StartupLogoConfig.KEY: return "仅跳过开场 Logo 动画 · 下次启动游戏生效";
            case "ui_auto_camera_restore": return "开始移动或停止转镜头后，等待并恢复一次";
            case "ui_sprint_threshold_v2": return "数值越大，需要把摇杆推得越远";
            case "ui_edge_sprint_haptic": return "摇杆触发冲刺时震动一次";
            case "ui_edge_sprint_haptic_strength": return "选择后立即试震；可重复选择当前档位";
            case "ui_vibrate": return "普通按键的点击反馈";
            default: return option.needsRestart() ? "重启生效" : "";
        }
    }
    private String requirement(Option option) {
        return option.key().equals("ui_vibrate") || option.key().equals("ui_edge_sprint_haptic")
                ? "需关闭系统“重定向振动”" : "";
    }
    private boolean slider(Option option) {
        String key = option.key();
        return key.equals("ui_cam") || key.equals("ui_wheel_gain") || key.equals("ui_sprint_threshold_v2")
                || key.equals("output_gamma");
    }
    private boolean toggle(Option option) {
        return option.choices().length == 2 && "关闭".equals(option.choices()[0]) && "开启".equals(option.choices()[1]);
    }
    private float drawGroup(Canvas c, int group, float x, float y, float width, boolean heading) {
        y += 10 * u;
        if (heading) { y += lines(c, TITLES[group], x, y, width, 19, TEXT) + 6 * u; }
        return drawRows(c, group, 0, KEYS[group].length, x, y, width);
    }
    private float drawRows(Canvas c, int group, int first, int last, float x, float y, float width) {
        for (int index = first; index < last; index++) {
            Option option = find(KEYS[group][index]); String description = description(option), requirement = requirement(option);
            boolean isSlider = slider(option);
            float labelDp = group == 2 ? (compact ? 14 : 16) : (compact ? 14 : 17);
            float descriptionDp = compact ? 10 : 12;
            float fieldW = Math.min((group == 2 ? 108 : 136) * u * font, width * .45f), labelW = width - fieldW - 12 * u;
            float labelH = lines(null, title(option), x, y, isSlider ? width - fieldW : labelW, labelDp, TEXT);
            float descH = description.isEmpty() ? 0 : lines(null, description, x, y, isSlider ? width : labelW, descriptionDp, MUTED) + (compact ? 2 : 3) * u;
            float reqH = requirement.isEmpty() ? 0 : lines(null, requirement, x, y, labelW, descriptionDp, YELLOW) + (compact ? 2 : 3) * u;
            float valueFont = compact ? 14 : 16;
            float valueH = Math.max(44 * u,
                    lines(null, option.choices()[option.index()], x, y, fieldW - 20 * u, valueFont, TEXT) + (compact ? 8 : 12) * u);
            float rowH = isSlider
                    ? labelH + (compact ? 56 : 50) * u + descH + (compact ? 4 : 12) * u
                    : Math.max(Math.max((compact ? 52 : 68) * u,
                                    labelH + descH + reqH + (compact ? 10 : 16) * u),
                            valueH + (compact ? 8 : 16) * u);
            RectF row = new RectF(x, y, x + width, y + rowH);
            RectF field;
            if (isSlider) {
                lines(c, title(option), x, y + 5 * u, width - fieldW, labelDp, TEXT);
                RectF value = new RectF(x + width - fieldW, y, x + width, y + labelH + 10 * u);
                label(c, option.choices()[option.index()], value, 16, TEXT);
                field = new RectF(x + 10 * u, y + labelH + 10 * u, x + width - 10 * u, y + labelH + 54 * u);
                paint.setStrokeWidth(3 * u); paint.setColor(LINE);
                c.drawLine(field.left, field.centerY(), field.right, field.centerY(), paint);
                float knob = field.left + field.width() * option.index() / Math.max(1, option.choices().length - 1);
                paint.setColor(ACCENT); c.drawLine(field.left, field.centerY(), knob, field.centerY(), paint);
                paint.setStyle(Paint.Style.FILL); c.drawCircle(knob, field.centerY(), 7 * u, paint);
                if (!description.isEmpty()) lines(c, description, x, field.bottom + 2 * u, width, descriptionDp, MUTED);
            } else {
                float textTop = y + (rowH - labelH - descH - reqH) / 2;
                lines(c, title(option), x, textTop, labelW, labelDp, TEXT);
                if (!description.isEmpty()) lines(c, description, x, textTop + labelH + (compact ? 2 : 3) * u, labelW, descriptionDp, MUTED);
                if (!requirement.isEmpty()) lines(c, requirement, x, textTop + labelH + descH + (compact ? 2 : 3) * u, labelW, descriptionDp, YELLOW);
                field = new RectF(x + width - fieldW, row.centerY() - valueH / 2, x + width, row.centerY() + valueH / 2);
                if (toggle(option)) {
                    RectF track = new RectF(field.right - 50 * u, row.centerY() - 13 * u, field.right, row.centerY() + 13 * u);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(option.index() == 0 ? 0xff665b5d : ACCENT);
                    c.drawRoundRect(track, track.height() / 2, track.height() / 2, paint);
                    paint.setColor(TEXT); c.drawCircle(track.left + (option.index() == 0 ? 13 : 37) * u, track.centerY(), 9 * u, paint);
                } else {
                    box(c, field, FIELD, false); box(c, field, 0xff715b5d, true);
                    String value = option.key().equals("fps_limit") ? (option.index() == 0 ? "不限制" : option.choices()[option.index()] + " FPS")
                            : option.choices()[option.index()];
                    label(c, value, field, valueFont, TEXT);
                }
            }
            hits.add(new Hit(OPTION, option, row, field, isSlider));
            paint.setColor(LINE); paint.setStrokeWidth(u); c.drawLine(x, row.bottom, x + width, row.bottom, paint);
            y = row.bottom;
        }
        return y;
    }

    private void drawPopup(Canvas c) {
        c.drawColor(0x99000000); popupHits.clear();
        String[] choices = popup.key().equals("lsfg_dll") ? new String[] {"选择文件", "移除文件"} : popup.choices();
        float pw = Math.min(420 * u, bounds.width() - 16 * u), ph = Math.min(bounds.height() - 16 * u,
                100 * u + choices.length * Math.max(46 * u, size(16) * 1.4f + 14 * u));
        popupBounds.set(bounds.centerX() - pw / 2, bounds.centerY() - ph / 2, bounds.centerX() + pw / 2, bounds.centerY() + ph / 2);
        box(c, popupBounds, BG, false); box(c, popupBounds, LINE, true);
        label(c, title(popup), new RectF(popupBounds.left, popupBounds.top, popupBounds.right, popupBounds.top + 48 * u), 17, TEXT);
        popupBody.set(popupBounds.left + 12 * u, popupBounds.top + 48 * u, popupBounds.right - 12 * u, popupBounds.bottom - 48 * u);
        int save = c.save(); c.clipRect(popupBody); float y = popupBody.top - popupScroll;
        for (int i = 0; i < choices.length; i++) {
            float rh = Math.max(46 * u, lines(null, choices[i], 0, 0, popupBody.width() - 24 * u, 16, TEXT) + 16 * u);
            RectF r = new RectF(popupBody.left, y, popupBody.right, y + rh);
            if (!popup.key().equals("lsfg_dll") && i == popup.index()) box(c, r, 0xff3d2220, false);
            label(c, choices[i], r, 16, TEXT); popupHits.add(new Hit(i, popup, r, r, false)); y += rh;
        }
        popupMaxScroll = Math.max(0, y + popupScroll - popupBody.bottom); popupScroll = Math.min(popupScroll, popupMaxScroll);
        c.restoreToCount(save);
        label(c, "取消", new RectF(popupBounds.left, popupBounds.bottom - 46 * u, popupBounds.right, popupBounds.bottom), 15, MUTED);
    }
    private Hit hit(float x, float y) {
        if(confirmAction!=0) {
            for(Hit h:popupHits)if(h.rect.contains(x,y))return h;
            return null;
        }
        if (popup != null) {
            if (popupBody.contains(x, y)) for (Hit hit : popupHits) if (hit.rect.contains(x, y)) return hit;
            return null;
        }
        for (Hit hit : hits) if (hit.rect.contains(x, y)
                && ((hit.action != OPTION && hit.action < CHEAT) || hit.action==RUNTIME+CheatState.RESET || content.contains(x, y))) return hit;
        return null;
    }
    private void changeSlider(Hit hit, float x) {
        int value = Math.round(Math.max(0, Math.min(1, (x - hit.field.left) / Math.max(u, hit.field.width())))
                * (hit.option.choices().length - 1));
        if (value != hit.option.index()) host.change(hit.option, value);
    }
    private boolean onTrack(Hit hit, float x, float y) {
        // Include the knob's radius at each endpoint; RectF.contains excludes its right/bottom edge.
        return x >= hit.field.left - 8 * u && x <= hit.field.right + 8 * u
                && y >= hit.field.top && y <= hit.field.bottom;
    }
    private void activate(Hit hit) {
        if (hit == null) return;
        if (hit.action < TITLES.length) { selectCategory(hit.action); return; }
        boolean runtimeHit=hit.action>=RUNTIME+CheatState.TIME&&hit.action<=RUNTIME+CheatState.FALL_SPEED;
        boolean runtimeDefault=CheatState.isRate(hit.action-RUNTIME_DEFAULT);
        if(runtimeHit||runtimeDefault) {
            int action=hit.action-(runtimeDefault?RUNTIME_DEFAULT:RUNTIME);
            if(pendingCheat>0)return;
            if(!cheatState.available(action)) {
                cheatNotice=cheatState.gate==0||cheatState.gate==-2?"正在等待游戏线程同步，请稍后再试":
                        cheatState.loaded!=1&&action!=CheatState.RESET?"请先载入存档并进入游戏":"当前引擎尚未提供此功能";
                return;
            }
            if(runtimeDefault)submitCheat(action,100);
            else if(CheatState.isRate(action)){popup=hit.option;popupScroll=0;popupHits.clear();}
            else submitCheat(action,action==CheatState.RESET?0:cheatState.enabled(action)?0:1);
            return;
        }
        if(hit.action>CHEAT && hit.action<=CHEAT+6) {
            int action=hit.action-CHEAT;
            if(pendingCheat>0)return;
            if(!cheatState.available(action)) {
                cheatNotice=cheatState.gate==0 || cheatState.gate==-2 ? "正在等待游戏线程同步，请稍后再试"
                        : cheatState.binding<0 ? "当前引擎不支持此功能"
                        : cheatState.loaded==1?"当前游戏尚未提供此接口，请稍后再试":"请先载入存档并进入游戏";return;
            }
            if(action==1)executeCheat(action);else {confirmAction=action;popupHits.clear();}
            return;
        }
        switch (hit.action) {
            case STAGE:popup=stageOption;popupScroll=0;popupHits.clear();break;
            case CONFIRM:int action=confirmAction;confirmAction=0;executeCheat(action);break;
            case CANCEL:confirmAction=0;break;
            case CLOSE: host.close(); cancelGesture(); break;
            case SUPPORT: host.support(); cancelGesture(); break;
            case RESTART: host.restart(); cancelGesture(); break;
            case EDIT: host.editLayout(); cancelGesture(); break;
            case OPTION:
                if (toggle(hit.option)) host.change(hit.option, 1 - hit.option.index());
                else { popup = hit.option; popupScroll = 0; popupHits.clear(); }
                break;
            default: break;
        }
    }
    boolean touch(MotionEvent event) {
        int action = event.getActionMasked(), index = event.getActionIndex();
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
            cancelGesture(); cancelled = true; return true;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            cancelled = false; pointer = event.getPointerId(index); downX = event.getX(index); downY = event.getY(index);
            initialScroll = popup == null ? scroll : popupScroll; gesture = 0; downHit = hit(downX, downY); return true;
        }
        if (cancelled || pointer == -1) return true;
        int p = event.findPointerIndex(pointer); if (p < 0) { cancelGesture(); return true; }
        float x = event.getX(p), y = event.getY(p), dx = x - downX, dy = y - downY;
        if (action == MotionEvent.ACTION_MOVE) {
            if(confirmAction!=0) { if(Math.max(Math.abs(dx),Math.abs(dy))>6*u)gesture=1;return true; }
            if (gesture == 0 && Math.max(Math.abs(dx), Math.abs(dy)) > 6 * u) {
                if (popup == null && downHit != null && downHit.slider && onTrack(downHit, downX, downY)
                        && Math.abs(dx) > Math.abs(dy)) gesture = 2;
                else gesture = 1;
            }
            if (gesture == 2) changeSlider(downHit, x);
            else if (gesture == 1 && (popup == null ? content : popupBody).contains(downX, downY)) {
                if (popup == null) scroll = Math.max(0, Math.min(maxScroll, initialScroll - dy));
                else popupScroll = Math.max(0, Math.min(popupMaxScroll, initialScroll - dy));
            }
        } else if (action == MotionEvent.ACTION_UP) {
            if (gesture == 2) changeSlider(downHit, x);
            else if (gesture == 0) {
                if(confirmAction!=0) {
                    Hit release=hit(x,y);
                    if(downHit!=null&&release!=null&&downHit.action==release.action)activate(release);
                } else if (popup != null) {
                    Hit release = hit(x, y);
                    if (downHit != null && release != null && downHit.action == release.action) {
                        Option selected = popup; int choice = release.action; popup = null;
                        if(selected==stageOption)powerStage=choice;
                        else if(selected instanceof RuntimeOption) {
                            RuntimeOption runtime=(RuntimeOption)selected;
                            if(cheatState.available(runtime.action)&&pendingCheat==0)submitCheat(runtime.action,runtime.value(choice));
                            else cheatNotice="玩家状态已改变，请返回游戏后重试";
                        }
                        else host.change(selected, selected.key().equals("lsfg_dll") ? (choice == 0 ? -1 : -2) : choice);
                    } else if (!popupBounds.contains(x, y) || y >= popupBody.bottom) popup = null;
                } else if (downHit != null && downHit.rect.contains(x, y)) {
                    if (downHit.slider && onTrack(downHit, downX, downY)) changeSlider(downHit, x);
                    else activate(downHit);
                } else if (!bounds.contains(downX, downY) && !bounds.contains(x, y)) host.close();
            }
            cancelGesture();
        }
        return true;
    }
}
