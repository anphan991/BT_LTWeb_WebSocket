package lt_web.controllers;

import lt_web.utils.Constant;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class ErrorServlet implements ErrorController {

    @RequestMapping("/error")
    public String handleError(Model model) {
        if (!model.containsAttribute("message")) {
            model.addAttribute("message", "Đã xảy ra lỗi.");
        }
        return Constant.View.ERROR;
    }
}
