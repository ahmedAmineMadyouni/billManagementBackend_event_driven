package tn.iteam.auditqueryservice.dto;

import lombok.*;

import java.util.List;

/**
 * Paginated Audit Response
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PagedAuditResponse {

    private List<AuditResponse> content;
    private Integer currentPage;
    private Integer totalPages;
    private Long totalElements;
    private Integer pageSize;
    private Boolean hasNext;
    private Boolean hasPrevious;
}
