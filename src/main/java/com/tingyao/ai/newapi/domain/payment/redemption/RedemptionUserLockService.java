package com.tingyao.ai.newapi.domain.payment.redemption;

import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;

/** 按用户维度拒绝同一进程中的并发兑换请求。 */
@Service
public class RedemptionUserLockService {

    private final ConcurrentMap<Integer, ReentrantLock> lockByUserId = new ConcurrentHashMap<>();

    public boolean tryAcquire(Integer userId) {
        if (userId == null || userId <= 0) {
            return false;
        }
        // 与 Go sync.Map 一致，锁对象按已出现的用户长期保留。
        ReentrantLock lock = lockByUserId.computeIfAbsent(userId, ignored -> new ReentrantLock());
        return lock.tryLock();
    }

    public void release(Integer userId) {
        if (userId == null) {
            return;
        }
        ReentrantLock lock = lockByUserId.get(userId);
        if (lock != null && lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }
}
