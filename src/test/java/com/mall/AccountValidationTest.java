package com.mall;
import com.mall.pojo.AccountRequests;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AccountValidationTest {
 @Test void nullUsernameIsRejected(){try(var factory=Validation.buildDefaultValidatorFactory()){assertFalse(factory.getValidator().validate(new AccountRequests.Register(null,"password123","nickname")).isEmpty());}}
}
