package com.example.order.config;

import com.example.order.domain.OrderStatus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;

/**
 * BSON {@code status} may use REST-style hyphens ({@code payment-authorised}) while Java enum
 * constants use underscores ({@code payment_authorised}). The default Mongo enum codec only
 * accepts {@link Enum#name()} values.
 */
@Configuration
public class OrderMongoConverters {

    @Bean
    MongoCustomConversions orderMongoCustomConversions() {
        return MongoCustomConversions.create(adapter -> adapter.registerConverter(new StringToOrderStatusConverter()));
    }

    @ReadingConverter
    static class StringToOrderStatusConverter implements Converter<String, OrderStatus> {

        @Override
        public OrderStatus convert(String source) {
            if (source == null || source.isBlank()) {
                return OrderStatus.created;
            }
            return OrderStatus.valueOf(source.replace('-', '_'));
        }
    }
}
