package com.ruoyi.lvheng.core.service;

import java.util.Locale;
import java.util.function.LongConsumer;

/**
 * 模型调用的瞬时网络错误重试。
 *
 * 只重试连接被掐断这一类：EOF、连接重置、管道破裂。
 * 业务错误（4xx、密钥不对、鉴权失败）不重试。超时也不重试，避免一次调用等上两个完整超时。
 * 最多额外重试 {@link #MAX_RETRIES} 次，间隔按次数加长。
 *
 * @author lvheng
 */
public final class LvAiRetries
{
    /** 首次失败之后再试的次数（一共最多 1 + MAX_RETRIES 次） */
    public static final int MAX_RETRIES = 2;

    private LvAiRetries()
    {
    }

    /** 第 retryIndex 次重试前等待多久（0 起：200ms、400ms） */
    public static long backoffMillis(int retryIndex)
    {
        int index = retryIndex < 0 ? 0 : retryIndex;
        return 200L * (index + 1L);
    }

    /** HTTP 4xx 是业务错误，调用方已经给出了明确结果，不要再打一次 */
    public static boolean isBusinessStatus(int status)
    {
        return status >= 400 && status < 500;
    }

    /**
     * 异常链上出现 EOF / 连接重置 / 管道破裂，且没有密钥、鉴权这类业务信号。
     */
    public static boolean isTransient(Throwable error)
    {
        if (error == null)
        {
            return false;
        }
        boolean sawTransient = false;
        Throwable cur = error;
        int depth = 0;
        while (cur != null && depth < 8)
        {
            if (isBusinessSignal(cur))
            {
                return false;
            }
            if (matchesTransient(cur))
            {
                sawTransient = true;
            }
            cur = cur.getCause();
            depth++;
        }
        return sawTransient;
    }

    public static void sleep(long millis)
    {
        if (millis <= 0)
        {
            return;
        }
        try
        {
            Thread.sleep(millis);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 跑一次调用。attempt 返回 ok 或 fail 就停；返回 retry 则退避后再试，直到用完次数。
     *
     * @return 实际打出去的次数
     */
    public static int execute(Attempt attempt, LongConsumer sleeper)
    {
        int tries = 0;
        for (int i = 0; i <= MAX_RETRIES; i++)
        {
            tries++;
            AttemptResult result;
            try
            {
                result = attempt.run();
            }
            catch (Exception e)
            {
                result = isTransient(e) ? AttemptResult.retry() : AttemptResult.fail();
            }
            if (result == null || result.success || !result.retry || i == MAX_RETRIES)
            {
                return tries;
            }
            long wait = backoffMillis(i);
            if (sleeper != null)
            {
                sleeper.accept(wait);
            }
            if (Thread.currentThread().isInterrupted())
            {
                return tries;
            }
        }
        return tries;
    }

    private static boolean isBusinessSignal(Throwable error)
    {
        String msg = messageOf(error);
        return msg.contains("invalid api key") || msg.contains("incorrect api key") || msg.contains("invalid_api_key")
                || msg.contains("authentication") || msg.contains("unauthorized") || msg.contains("permission denied")
                || msg.contains("密钥");
    }

    private static boolean matchesTransient(Throwable error)
    {
        String name = error.getClass().getSimpleName();
        if ("EOFException".equals(name) || "ClosedChannelException".equals(name))
        {
            return true;
        }
        String msg = messageOf(error);
        return msg.contains("eof") || msg.contains("connection reset") || msg.contains("broken pipe")
                || msg.contains("connection abort") || msg.contains("forcibly closed")
                || msg.contains("unexpected end of") || msg.contains("header parser received no bytes")
                || msg.contains("连接重置") || msg.contains("连接被重置") || msg.contains("远程主机强迫关闭");
    }

    private static String messageOf(Throwable error)
    {
        String msg = error.getMessage();
        if (msg == null)
        {
            msg = "";
        }
        return (error.getClass().getSimpleName() + " " + msg).toLowerCase(Locale.ROOT);
    }

    /** 单次调用的结论 */
    public interface Attempt
    {
        AttemptResult run() throws Exception;
    }

    /** 一次尝试的结论：成功、业务失败（停）、瞬时失败（可再试） */
    public static final class AttemptResult
    {
        public final boolean success;
        public final boolean retry;

        private AttemptResult(boolean success, boolean retry)
        {
            this.success = success;
            this.retry = retry;
        }

        public static AttemptResult ok()
        {
            return new AttemptResult(true, false);
        }

        public static AttemptResult fail()
        {
            return new AttemptResult(false, false);
        }

        public static AttemptResult retry()
        {
            return new AttemptResult(false, true);
        }
    }
}
