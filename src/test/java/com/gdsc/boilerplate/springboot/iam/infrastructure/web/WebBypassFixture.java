package com.gdsc.boilerplate.springboot.iam.infrastructure.web;

import com.gdsc.boilerplate.springboot.iam.application.service.LoginService;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;

public record WebBypassFixture(LoginService service, UserRepository users) {}
