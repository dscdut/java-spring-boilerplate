package com.gdsc.boilerplate.springboot.payment.application;

import com.gdsc.boilerplate.springboot.iam.application.api.AccountLookupFixture;
import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;

public class PaymentModuleFixture {
    public record PublicApiCaller(AccountLookupFixture accounts) {}

    public static final class MisplacedService {
    }

    public record InternalDtoCaller(AccountView account) {}
}
