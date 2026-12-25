package com.dotran.oms.customer.application.usecase;

import com.dotran.oms.customer.application.command.SaveProfileCmd;
import com.dotran.oms.customer.application.dto.SavedProfile;

public interface SaveProfileUseCase {

    SavedProfile save(SaveProfileCmd cmd);
}
