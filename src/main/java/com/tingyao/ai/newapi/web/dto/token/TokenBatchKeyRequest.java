package com.tingyao.ai.newapi.web.dto.token;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 批量查看完整令牌的受限请求。 */
@Getter
@Setter
public class TokenBatchKeyRequest {

    @NotEmpty(message = "ids must not be empty")
    @Size(max = 100, message = "ids size must be less than or equal to 100")
    private List<Integer> ids;
}
