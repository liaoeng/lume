package io.lume.platform.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.lume.platform.infrastructure.persistence.po.DictTypePO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface DictTypeMapper extends BaseMapper<DictTypePO> {

    @Select("SELECT * FROM plt_dict_type WHERE id = #{id} AND deleted = FALSE FOR UPDATE")
    DictTypePO selectByIdForUpdate(@Param("id") Long id);

    @Select("SELECT * FROM plt_dict_type WHERE code = #{code} AND deleted = FALSE FOR SHARE")
    DictTypePO selectActiveByCodeForShare(@Param("code") String code);
}
