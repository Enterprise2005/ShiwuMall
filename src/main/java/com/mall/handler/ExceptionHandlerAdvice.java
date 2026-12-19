package com.mall.handler;
import com.mall.exception.BusinessException;
import com.mall.pojo.Result;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
@RestControllerAdvice
public class ExceptionHandlerAdvice {
 @ExceptionHandler(BusinessException.class) public ResponseEntity<?> business(BusinessException e){return ResponseEntity.status(e.status()).body(new Result<>(e.code(),e.getMessage(),null));}
 @ExceptionHandler(MethodArgumentNotValidException.class) public ResponseEntity<?> validation(){return ResponseEntity.badRequest().body(new Result<>("VALIDATION_ERROR","请检查输入格式及长度",null));}
 @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,org.springframework.web.bind.MissingServletRequestParameterException.class,org.springframework.web.multipart.MaxUploadSizeExceededException.class,org.springframework.web.multipart.support.MissingServletRequestPartException.class}) public ResponseEntity<?> malformed(){return ResponseEntity.badRequest().body(new Result<>("INVALID_REQUEST","请求格式、参数或上传大小错误",null));}
 @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class) public ResponseEntity<?> duplicate(){return ResponseEntity.status(409).body(new Result<>("DUPLICATE_REQUEST","记录已存在，请刷新后重试",null));}
 @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class) public ResponseEntity<?> method(org.springframework.web.HttpRequestMethodNotSupportedException e){return ResponseEntity.status(405).headers(e.getHeaders()).body(new Result<>("METHOD_NOT_ALLOWED","请求方法不支持",null));}
 @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class) public ResponseEntity<?> notFound(){return ResponseEntity.status(404).body(new Result<>("NOT_FOUND","资源不存在",null));}
 @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class) public ResponseEntity<?> mediaType(org.springframework.web.HttpMediaTypeNotSupportedException e){return ResponseEntity.status(415).headers(e.getHeaders()).body(new Result<>("UNSUPPORTED_MEDIA_TYPE","请求内容类型不支持",null));}
 @ExceptionHandler(Exception.class) public ResponseEntity<?> unexpected(Exception e){org.slf4j.LoggerFactory.getLogger(getClass()).error("请求失败，异常类型={}",e.getClass().getSimpleName());return ResponseEntity.internalServerError().body(new Result<>("INTERNAL_ERROR","服务暂时不可用",null));}
}
