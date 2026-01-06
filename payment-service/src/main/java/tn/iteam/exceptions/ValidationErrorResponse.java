package tn.iteam.exceptions;

import lombok.*;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Validation Error Response
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ValidationErrorResponse {

    private LocalDateTime timestamp;
    private Integer status;
    private String error;
    private String message;
    private Map<String, String> fieldErrors;
}
