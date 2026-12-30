package com.gdsc.boilerplate.springboot.iam.infrastructure.web;

import com.gdsc.boilerplate.springboot.iam.application.service.LoginService;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;

public final class WebBypassFixture {
    LoginService service;
    UserRepository users;
}
