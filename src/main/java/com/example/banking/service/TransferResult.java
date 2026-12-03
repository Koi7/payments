package com.example.banking.service;

import com.example.banking.dao.entity.Transfer;

public final class TransferResult {

    private final Transfer transfer;
    private final boolean replayed;

    private TransferResult(Transfer transfer, boolean replayed) {
        this.transfer = transfer;
        this.replayed = replayed;
    }

    public static TransferResult created(Transfer transfer) {
        return new TransferResult(transfer, false);
    }

    public static TransferResult replayed(Transfer transfer) {
        return new TransferResult(transfer, true);
    }

    public Transfer getTransfer() {
        return transfer;
    }

    public boolean isReplayed() {
        return replayed;
    }
}
