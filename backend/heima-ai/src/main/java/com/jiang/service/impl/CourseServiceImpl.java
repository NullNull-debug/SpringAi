package com.jiang.service.impl;

import com.jiang.entity.po.Course;
import com.jiang.mapper.CourseMapper;
import com.jiang.service.ICourseService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class CourseServiceImpl extends ServiceImpl<CourseMapper, Course> implements ICourseService {

}
