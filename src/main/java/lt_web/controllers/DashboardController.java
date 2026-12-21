package lt_web.controllers;

import java.util.List;
import java.util.Map;
import lt_web.dto.ProductDTO;
import lt_web.dto.UserDTO;
import lt_web.services.CategoryService;
import lt_web.services.ProductService;
import lt_web.services.UserService;
import lt_web.services.VideoService;
import lt_web.utils.Constant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {
    private final UserService userService;
    private final ProductService productService;
    private final CategoryService categoryService;
    private final VideoService videoService;

    @Autowired
    public DashboardController(
            UserService userService,
            ProductService productService,
            CategoryService categoryService,
            VideoService videoService) {
        this.userService = userService;
        this.productService = productService;
        this.categoryService = categoryService;
        this.videoService = videoService;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        int totalUsers = userService.count();
        int activeUsers = userService.countByStatus(1);
        int adminUsers = userService.countByRole(1);
        long totalProducts = productService.count();
        int totalCategories = categoryService.count();
        int totalVideos = videoService.count();

        Map<Integer, Long> countsByUser = productService.countProductsByUsers();
        List<UserDTO> userSummaries = userService.findAll(0, 10).stream()
                .map(u -> {
                    UserDTO dto = userService.toDto(u);
                    if (dto != null) {
                        dto.setProductCount(countsByUser.getOrDefault(u.getId(), 0L));
                    }
                    return dto;
                })
                .toList();
        List<ProductDTO> latestProducts = productService.findLatest(6);

        model.addAttribute("totalUsers", totalUsers);
        model.addAttribute("activeUsers", activeUsers);
        model.addAttribute("adminUsers", adminUsers);
        model.addAttribute("totalProducts", totalProducts);
        model.addAttribute("totalCategories", totalCategories);
        model.addAttribute("totalVideos", totalVideos);
        model.addAttribute("userSummaries", userSummaries);
        model.addAttribute("latestProducts", latestProducts);
        return Constant.View.DASHBOARD;
    }
}
