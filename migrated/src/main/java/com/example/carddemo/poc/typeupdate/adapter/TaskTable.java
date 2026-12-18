package com.example.carddemo.poc.typeupdate.adapter;

import com.example.carddemo.poc.typeupdate.application.TransactionTypeTable;

/** The table as one CICS task sees it; closing it ends the task's unit of work. */
public interface TaskTable extends TransactionTypeTable, AutoCloseable {

    @Override
    void close();
}
