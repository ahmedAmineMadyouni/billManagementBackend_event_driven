package tn.iteam.exceptions;

import lombok.*;

import java.time.LocalDateTime;

/**
 * Base Error Response
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ErrorResponse {

    private LocalDateTime timestamp;
    private Integer status;
    private String error;
    private String message;
}
