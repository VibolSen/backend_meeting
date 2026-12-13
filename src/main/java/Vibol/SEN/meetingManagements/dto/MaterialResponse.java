package Vibol.SEN.meetingManagements.dto;

import Vibol.SEN.meetingManagements.model.enums.MaterialType;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaterialResponse {
    private Long materialId;
    private String name;
    private MaterialType type;
    private Integer quantityAvailable;
    private Integer lowStockThreshold;
    private Double unitCost;
    private String vendorName;
    private Boolean lowStock;
}
