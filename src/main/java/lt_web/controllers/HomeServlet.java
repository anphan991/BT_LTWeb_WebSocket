package lt_web.controllers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lt_web.dto.ProductDTO;
import lt_web.entity.Category;
import lt_web.entity.User;
import lt_web.entity.Video;
import lt_web.exceptions.DataAccessException;
import lt_web.security.SecurityUtils;
import lt_web.services.CategoryService;
import lt_web.services.ProductService;
import lt_web.services.UserService;
import lt_web.services.VideoService;
import lt_web.utils.Constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class HomeServlet {
    private static final Logger LOGGER = LoggerFactory.getLogger(HomeServlet.class);

    private final CategoryService cateService;
    private final VideoService videoService;
    private final UserService userService;
    private final ProductService productService;

    // giu constructor 3 tham so cho unit test doc lap
    public HomeServlet(CategoryService cateService, VideoService videoService, UserService userService) {
        this(cateService, videoService, userService, null);
    }

    @Autowired
    public HomeServlet(
            CategoryService cateService,
            VideoService videoService,
            UserService userService,
            ProductService productService) {
        this.cateService = cateService;
        this.videoService = videoService;
        this.userService = userService;
        this.productService = productService;
    }

    @GetMapping({"/", "/index", "/home", "/admin", "/admin/home", "/manager/home"})
    public String home(
            @RequestParam(value = "keyword", required = false) String keyword,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model) {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        String path = resolvePath(request);
        if ("/admin".equals(path) || "/admin/home".equals(path) || "/manager/home".equals(path)) {
            return "redirect:/admin/category/list";
        }

        User currentUser = SecurityUtils.resolveCurrentUser(request, userService);
        long userCount = 0;
        long productCount = 0;
        try {
            if (userService != null) {
                userCount = userService.count();
            }
            if (productService != null) {
                productCount = productService.count();
            }
        } catch (Exception e) {
            LOGGER.warn("Không thể tải số liệu tổng quan", e);
        }
        model.addAttribute("userCount", userCount);
        model.addAttribute("productCount", productCount);

        boolean authenticated = currentUser != null;
        if (!authenticated && !"/home".equals(path)) {
            model.addAttribute("latestVideos", List.of());
            model.addAttribute("latestProducts", List.of());
            model.addAttribute("cateList", List.of());
            return Constant.View.INDEX;
        }

        List<Video> latestVideos;
        try {
            latestVideos = videoService.findLatest(10);
        } catch (DataAccessException e) {
            LOGGER.warn("Không thể tải danh sách video mới nhất", e);
            latestVideos = List.of();
            model.addAttribute("videoDbError", "Không thể tải danh sách video mới nhất. Hãy kiểm tra kết nối DB.");
        }
        model.addAttribute("latestVideos", latestVideos);

        List<ProductDTO> latestProducts = List.of();
        long myProductCount = 0;
        if (productService != null) {
            try {
                latestProducts = productService.findLatest(6);
                if (currentUser != null) {
                    myProductCount = productService.countByUserId(currentUser.getId());
                }
            } catch (Exception e) {
                LOGGER.warn("Không thể tải danh sách sản phẩm nổi bật", e);
            }
        }
        model.addAttribute("latestProducts", latestProducts);
        model.addAttribute("myProductCount", myProductCount);

        List<Category> cateList;
        try {
            if (keyword != null && !keyword.isBlank()) {
                cateList = cateService.search(keyword);
                model.addAttribute("keyword", keyword);
            } else {
                cateList = cateService.getAll();
            }
        } catch (DataAccessException e) {
            LOGGER.warn("Không thể tải danh mục cho trang public", e);
            cateList = List.of();
            model.addAttribute("dbError", "Không thể tải danh mục. Hãy kiểm tra kết nối cơ sở dữ liệu.");
        }
        model.addAttribute("cateList", cateList);

        if ("/home".equals(path)) {
            return Constant.View.HOME;
        }
        return Constant.View.INDEX;
    }

    private String resolvePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            String stripped = uri.substring(ctx.length());
            return stripped.isEmpty() ? "/" : stripped;
        }
        return uri;
    }
}
