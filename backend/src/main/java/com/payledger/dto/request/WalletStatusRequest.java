package com.payledger.dto.request;

import com.payledger.enums.WalletStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WalletStatusRequest {

    @NotNull(message = "Status is required")
    private WalletStatus status;
}
