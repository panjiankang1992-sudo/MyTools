package com.yuyutian.mytools.scheduler.job;

import com.yuyutian.mytools.localfile.service.tagging.TaggerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时打标签任务。
 * 定期处理未打标签的文件，调用打标签服务进行标签识别。
 *
 * @author mytools
 * @since 2026-05-04
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaggingJob {

    private final TaggerService taggerService;

    /** 每次处理的批次大小 */
    @Value("${tagging.job.batch-size:10}")
    private int batchSize;

    /** 单次调度最多消费的批次数，避免积压清空时长期占用调度线程。 */
    @Value("${tagging.job.max-batches-per-run:10}")
    private int maxBatchesPerRun;

    /**
     * 每小时执行一次打标签任务。
     * 从未打标签的文件队列中获取文件进行处理。
     */
    @Scheduled(fixedDelayString = "${tagging.job.fixed-delay-ms:60000}",
            initialDelayString = "${tagging.job.initial-delay-ms:10000}")
    public void processUntaggedFiles() {
        log.info("开始执行定时打标签任务");
        try {
            int totalSuccessCount = 0;
            int maxBatches = Math.max(1, maxBatchesPerRun);
            for (int batch = 0; batch < maxBatches; batch++) {
                // 分批循环消费，避免一次查询加载全部文件。
                int successCount = taggerService.processUntaggedFiles(batchSize);
                totalSuccessCount += successCount;
                if (successCount < batchSize) {
                    break;
                }
            }
            // 成人内容判断使用独立模型请求和独立状态，并按同样的批次上限消费。
            int adultSuccessCount = 0;
            for (int batch = 0; batch < maxBatches; batch++) {
                adultSuccessCount = taggerService.processAdultClassifications(batchSize);
                if (adultSuccessCount < batchSize) {
                    break;
                }
            }
            log.info("定时打标签任务完成，成功处理: {} 个文件", totalSuccessCount);
        } catch (Exception e) {
            log.error("定时打标签任务执行失败", e);
        }
    }
}
