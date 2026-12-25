package com.dotran.oms.customer.application.usecase;

import com.dotran.oms.customer.application.command.DeleteProfileCmd;

public interface DeleteProfileUseCase {

    void delete(DeleteProfileCmd cmd);
}
