package com.idverify.exception;

public class DuplicateTransactionException extends BaseException {

    public DuplicateTransactionException(String transactionId) {
        super(ErrorCode.DUPLICATE_TRANSACTION_ID, "Transaction id is already bound to another job: " + transactionId);
    }
}
