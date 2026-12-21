package lt_web.controllers;

import lt_web.utils.Constant;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** MVC Controller render giao dien AJAX JWT Profile & Nimbus Console. */
@Controller
public class AuthViewController {

    @GetMapping({"/user/profile", "/jwt"})
    public String jwtProfilePage() {
        return Constant.View.JWT_PROFILE;
    }
}
