
package ma.emsi.ebankservice.entities;

import jakarta.persistence.*;
import lombok.*;
import ma.emsi.ebankservice.enums.AccountType;

import java.time.LocalDate;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BankAccount {

    @Id
    private String id;

    @Column(precision = 60, scale = 30, nullable = false)
    private java.math.BigDecimal balance;

    private LocalDate createdAt;

    @Enumerated(EnumType.STRING)
    private AccountType type;

    private Long customerId;
}
