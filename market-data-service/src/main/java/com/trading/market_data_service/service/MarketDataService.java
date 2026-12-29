package com.trading.market_data_service.service;

import com.trading.market_data_service.dto.StockPrice;
import com.trading.market_data_service.entity.Stock;
import com.trading.market_data_service.repository.StockRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@RequiredArgsConstructor
@Service
public class MarketDataService {
    private final StockRepository stockRepository;

    /*
    concurrent hashmap for thread safety
     */
    private final Map<String,StockPrice> stockPrices=new ConcurrentHashMap<>();

    /*
    intitialize the stock prices with some default values
    @PostContruct runs when the context is ready
     */
    @PostConstruct
    public void initializedPrices() {
        log.info("Initializing stock prices...");
        List<Stock> stocks=stockRepository.findByActiveTrue();
        if(stocks.isEmpty()){
            log.warn("No active stocks found in the database.");
            return;
        }
        for (Stock stock : stocks) {
            StockPrice stockPrice = StockPrice.builder()
                    .symbol(stock.getSymbol())
                    .companyName(stock.getCompanyName())
                    .price(stock.getInitialPrice())
                    .change(BigDecimal.ZERO)
                    .changePercent(BigDecimal.ZERO)
                    .high(stock.getInitialPrice())
                    .low(stock.getInitialPrice())
                    .open(stock.getInitialPrice())
                    .volume(0L)
                    .timestamp(LocalDateTime.now())
                    .build();
            stockPrices.put(stock.getSymbol(), stockPrice);
            log.info("Loaded stock price for{}", stock.getSymbol());

    }
        log.info("Stock prices initialized successfully.{}", stockPrices.size());
    }

    /**
     * Scheduled Price changes Every 2 seconds
     */
    @Scheduled(fixedRateString = "${market.price-update-interval}")
    public void updatePrice(){
        if(stockPrices.isEmpty()){
            log.warn("No stock prices available for update.");
            return;
        }
        stockPrices.forEach((symbol, stockPrice) -> {);
            BigDecimal oldPrice = stockPrice.getPrice();
            BigDecimal newPrice = oldPrice.add(BigDecimal.valueOf(Math.random() * 10 - 5)); // Random change between -5 and +5
            BigDecimal change = newPrice.subtract(oldPrice);
            BigDecimal changePercent = change.divide(oldPrice, BigDecimal.ROUND_HALF_UP).multiply(BigDecimal.valueOf(100));

            stockPrice.setPrice(newPrice);
            stockPrice.setChange(change);
            stockPrice.setChangePercent(changePercent);
            stockPrice.setHigh(newPrice.max(stockPrice.getHigh()));
            stockPrice.setLow(newPrice.min(stockPrice.getLow()));
            stockPrice.setVolume(stockPrice.getVolume() + (long)(Math.random() * 1000)); // Random volume increment
            stockPrice.setTimestamp(LocalDateTime.now());

            log.info("Updated price for {}: {}", symbol, newPrice);
        }
    }

}
