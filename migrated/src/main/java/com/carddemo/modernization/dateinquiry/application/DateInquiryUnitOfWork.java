package com.carddemo.modernization.dateinquiry.application;

/**
 * Port for EXEC CICS SYNCPOINT (CODATE01.cbl:275-277): commits the gets and puts done since the last commit. The
 * run never backs out; what is left uncommitted when the run ends is decided by the runtime (as CICS task end does).
 */
public interface DateInquiryUnitOfWork {

    void commit();
}
