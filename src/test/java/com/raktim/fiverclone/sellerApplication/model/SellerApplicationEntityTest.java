package com.raktim.fiverclone.sellerApplication.model;

import com.raktim.fiverclone.sellerApplication.enums.SellerApplicationStatus;
import com.raktim.fiverclone.utils.ExceptionTestUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class SellerApplicationEntityTest {

    @ParameterizedTest
    @EnumSource(value = SellerApplicationStatus.class, names = {"DRAFT", "CHANGES_REQUIRED"})
    @DisplayName("Given a draft or changes-required application, Then it can be edited")
    void editable(SellerApplicationStatus status) {
        SellerApplicationEntity application = SellerApplicationEntity.builder().status(status).build();

        assertDoesNotThrow(application::ensureEditable);
    }

    @ParameterizedTest
    @EnumSource(
            value = SellerApplicationStatus.class,
            names = {"DRAFT", "CHANGES_REQUIRED"},
            mode = EnumSource.Mode.EXCLUDE
    )
    @DisplayName("Given any other status, Then editing is rejected")
    void notEditable(SellerApplicationStatus status) {
        SellerApplicationEntity application = SellerApplicationEntity.builder().status(status).build();

        ExceptionTestUtil.assertBusinessException(
                HttpStatus.FORBIDDEN,
                "EDITING_NOT_ALLOWED",
                "This seller application can only be edited while it is in DRAFT or CHANGES_REQUIRED status.",
                application::ensureEditable
        );
    }
}
