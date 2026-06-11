package com.jiang.service.impl;

import com.jiang.entity.po.School;
import com.jiang.mapper.SchoolMapper;
import com.jiang.service.ISchoolService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class SchoolServiceImpl extends ServiceImpl<SchoolMapper, School> implements ISchoolService {

}
