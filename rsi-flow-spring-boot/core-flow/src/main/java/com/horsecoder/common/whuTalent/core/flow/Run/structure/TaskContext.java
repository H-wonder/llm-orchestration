package com.horsecoder.common.whuTalent.core.flow.Run.structure;

/**
 * 当前任务的运行时上下文。
 *
 * <p>bridge 是“一个任务一个进程”，所以这里只保存当前线程/请求对应的 bridge 地址。
 * 目前后端按请求串行执行，先用静态变量即可；后续并发时需要改成按请求传递。</p>
 */
public final class TaskContext {

    public static final String DEFAULT_BRIDGE = "http://127.0.0.1:8765";

    private static volatile String bridgeUrl = DEFAULT_BRIDGE;

    private TaskContext() {
    }

    public static String getBridgeUrl() {
        return bridgeUrl;
    }

    public static void setBridgeUrl(String url) {
        if (url == null || url.trim().isEmpty()) {
            bridgeUrl = DEFAULT_BRIDGE;
        } else {
            bridgeUrl = url.trim();
        }
    }
}
