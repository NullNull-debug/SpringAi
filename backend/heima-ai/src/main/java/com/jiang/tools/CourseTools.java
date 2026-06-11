package com.jiang.tools;

import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.jiang.entity.po.Course;
import com.jiang.entity.po.CourseReservation;
import com.jiang.entity.po.School;
import com.jiang.entity.query.CourseQuery;
import com.jiang.service.ICourseReservationService;
import com.jiang.service.ICourseService;
import com.jiang.service.ISchoolService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@RequiredArgsConstructor
@Component
public class CourseTools {
    
    private final ICourseService courseService;
    private final ISchoolService schoolService;
    private final ICourseReservationService courseReservationService;

    @Tool(description = "根据条件查询课程")
    public List<Course> queryCourse(@ToolParam(description = "查询的条件") CourseQuery courseQuery) {
        
        if(courseQuery == null){
            return courseService.list();
        }
        
        QueryChainWrapper<Course> wrapper = courseService.query()
                .eq(courseQuery.getType() != null, "Type", courseQuery.getType())
                .le(courseQuery.getEdu() != null, "Edu", courseQuery.getEdu());
        
        if(courseQuery.getSorts() != null && !courseQuery.getSorts().isEmpty()){
            for (CourseQuery.Sort sort : courseQuery.getSorts()) {
                wrapper.orderBy(true, sort.getAsc(), sort.getField());
            }
        }
        
        return wrapper.list();
    }

    @Tool(description = "查询所有校区")
    public List<School> querySchool() {
        return schoolService.list();
    }

    @Tool(description = "生成预约单，返回预约单号")
    public Integer createCourseReservation(
            @ToolParam(description = "预约课程") String course,
            @ToolParam(description = "预约校区") String school,
            @ToolParam(description = "学生姓名") String studentName,
            @ToolParam(description = "联系电话") String contactInfo,
            @ToolParam(description = "备注", required = false) String remark
    ) {
        
        CourseReservation courseReservation = new CourseReservation();
        
        courseReservation.setCourse(course);
        courseReservation.setSchool(school);
        courseReservation.setStudentName(studentName);
        courseReservation.setContactInfo(contactInfo);
        courseReservation.setRemark(remark);
        
        courseReservationService.save(courseReservation);
        
        return courseReservation.getId();
    }
}
