package com.aquasense.customer;

import com.aquasense.customer.application.CustomerCsvImportParser;
import com.aquasense.customer.application.CustomerImportService;
import com.aquasense.customer.application.InvalidCustomerImportException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomerCsvImportParserTest {

    @Test
    void parsesQuotedFieldsAndOptionalConnection() {
        UUID orgUnitId = UUID.randomUUID();
        String csv =
                """
                customerNumber,customerType,fullName,phone,email,address,connectionNumber,organizationUnitId,serviceType,serviceAddress
                C-1,INDIVIDUAL,"Name, Jr.",,,,SC-1,%s,POTABLE_WATER,"Line 1"
                C-2,BUSINESS,Plain Name,,,,,,,
                """
                        .formatted(orgUnitId);

        var rows = CustomerCsvImportParser.parse(csv);
        assertThat(rows).hasSize(2);
        CustomerImportService.CustomerImportRow first = rows.getFirst();
        assertThat(first.fullName()).isEqualTo("Name, Jr.");
        assertThat(first.connection().connectionNumber()).isEqualTo("SC-1");
        assertThat(first.connection().organizationUnitId()).isEqualTo(orgUnitId);
        assertThat(rows.get(1).connection()).isNull();
    }

    @Test
    void parsesOptionalConnectionCoordinates() {
        UUID orgUnitId = UUID.randomUUID();
        String csv =
                """
                customerNumber,customerType,fullName,connectionNumber,organizationUnitId,serviceType,serviceLatitude,serviceLongitude
                C-3,INDIVIDUAL,Geo User,SC-3,%s,POTABLE_WATER,9.01,38.76
                """
                        .formatted(orgUnitId);

        var rows = CustomerCsvImportParser.parse(csv);
        assertThat(rows).hasSize(1);
        var connection = rows.getFirst().connection();
        assertThat(connection.serviceLatitude()).isEqualByComparingTo("9.01");
        assertThat(connection.serviceLongitude()).isEqualByComparingTo("38.76");
    }

    @Test
    void rejectsMissingRequiredHeader() {
        assertThatThrownBy(() -> CustomerCsvImportParser.parse("fullName\nx"))
                .isInstanceOf(InvalidCustomerImportException.class)
                .hasMessageContaining("customerNumber");
    }
}