package com.trading.market_data_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "stocks")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Stock {
    @Id
    @Column(name = "symbol")
    private String symbol;

    @Column(name = "company_name",nullable = false)
    private String CompanyName;

    @Column(name = "initial_price",nullable = false, precision = 15, scale = 2)
    private BigDecimal initialPrice;

    @Column(name = "current_price",nullable = false)
    private String exchange;//nse,bse

    @Column(name = "currency",nullable = false)
    private String currency;//INR USD DRM

    @Column(name = "active")
    private boolean active=true;

}
