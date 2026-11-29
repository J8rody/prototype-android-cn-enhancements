package com.protore.game;

/** Launcher preference applied to the selected art.rcf before SDL starts. */
final class RadarPositionConfig {
    static final String KEY="launcher_radar_position";
    static final int DEFAULT_INDEX=0;
    static final String TITLE="雷达位置";
    static final String DESCRIPTION="选择后自动修改 art.rcf，雷达与旁边的状态提示一起移动。";
    static final String FILE_NOTICE="首次保存原 HUD 备份；可恢复修改前的位置。首次应用或切换时需要临时归档空间。";
    static final String[] CHOICES={"恢复修改前（未修改则保持原样）","左上角","右上角"};
    static int sanitizeIndex(int index){return index>=0&&index<CHOICES.length?index:DEFAULT_INDEX;}
    static String choice(int index){return CHOICES[sanitizeIndex(index)];}
    static String appliedLabel(int index){return "已应用："+(sanitizeIndex(index)==0?"修改前的位置":choice(index));}
    private RadarPositionConfig(){}
}
