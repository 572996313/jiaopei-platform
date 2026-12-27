package com.cornerstone.core.common.security;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

/**
 * 敏感字符串字段的MyBatis类型处理器：写库前做确定性加密（{@code enc:v2:}），
 * 读库后自动解密。使用方式：实体类标 {@code @TableName(autoResultMap = true)}，
 * 字段标 {@code @TableField(typeHandler = SensitiveStringTypeHandler.class)}。
 *
 * <p>注意 MyBatis-Plus 的 Wrapper 条件不会自动经过 TypeHandler，等值/包含查询必须由
 * {@code QueryDefinition}/{@code QueryConditionSupport} 显式翻译为密文或搜索令牌。</p>
 */
@MappedTypes(String.class)
@MappedJdbcTypes(JdbcType.VARCHAR)
public class SensitiveStringTypeHandler extends BaseTypeHandler<String> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
        throws SQLException {
        ps.setString(i, SensitiveCipher.current().encryptDeterministic(parameter));
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return SensitiveCipher.current().decrypt(rs.getString(columnName));
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return SensitiveCipher.current().decrypt(rs.getString(columnIndex));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return SensitiveCipher.current().decrypt(cs.getString(columnIndex));
    }
}
