package ru.dentalclinic.controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.http.HttpStatus;
@ControllerAdvice
public class RequestErrorAdvice {
    @ExceptionHandler({IllegalArgumentException.class, org.springframework.web.bind.MissingServletRequestParameterException.class, org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class, jakarta.validation.ConstraintViolationException.class})
    public ModelAndView invalid(Exception ex, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        if(request.getRequestURI().startsWith(request.getContextPath()+"/portal/availability")) {
            response.setStatus(400); response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"error\":\"Некорректные параметры календаря.\"}"); return null;
        }
        return page(HttpStatus.BAD_REQUEST, "Проверьте введённые данные и повторите операцию.");
    }
    @ExceptionHandler(java.util.NoSuchElementException.class)
    public ModelAndView missing(Exception ex) { return page(HttpStatus.NOT_FOUND, "Запрошенная запись не найдена."); }
    @ExceptionHandler({org.springframework.dao.DataIntegrityViolationException.class, org.springframework.dao.PessimisticLockingFailureException.class})
    public ModelAndView conflict(Exception ex) { return page(HttpStatus.CONFLICT, "Операция невозможна: данные связаны с другими записями или уже изменены. Обновите страницу."); }
    private ModelAndView page(HttpStatus status, String message) { ModelAndView result=new ModelAndView("error/request"); result.setStatus(status); result.addObject("message",message); return result; }
}
