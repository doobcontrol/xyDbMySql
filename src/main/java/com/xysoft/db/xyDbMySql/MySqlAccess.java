package com.xysoft.db.xyDbMySql;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.UUID;

import com.xysoft.db.xyDbService.XyDataSource;
import com.xysoft.db.xyDbService.IDbAccess;

public class MySqlAccess implements IDbAccess {

	private Connection  c;
	static XyDataSource xyDataSource;
	
	boolean adminMode=false;
	private Connection getConn() {
		if(adminMode) {
			return c;
		}
		else {
			return xyDataSource.getConnection();
		}
	}
	
	@Override
	public void Open(String connectString) {
		if(xyDataSource==null) {
			xyDataSource = new XyDataSource("com.mysql.cj.jdbc.Driver",connectString);
		}
		//Class.forName("com.mysql.jdbc.Driver");
		//c = DriverManager.getConnection(connectString);
	}

	@Override
	public void Close() throws SQLException {
		if(c!=null) {
			c.close();
		}
		if(xyDataSource!=null) {
			//释放
			xyDataSource.close();
			xyDataSource=null;
		}
	}

	@Override
	public ArrayList<LinkedHashMap<String, String>> exeSqlForDataSet(String SqlStr) throws SQLException {
		Connection  conn=getConn();	
		Statement stmt = conn.createStatement();
		ResultSet rs = stmt.executeQuery(SqlStr);	
		ArrayList<LinkedHashMap<String, String>> retAl = new ArrayList<LinkedHashMap<String, String>>();
		try {
			LinkedHashMap<String, String> tLhm;
			ResultSetMetaData metadata = rs.getMetaData();
			int columnCount = metadata.getColumnCount();
			while (rs.next()) {
				tLhm=new LinkedHashMap<String, String>();
				for(int i=1; i<=columnCount; i++) {
					tLhm.put(metadata.getColumnLabel(i), rs.getString(i));
				}
				retAl.add(tLhm);
			}
		}
		finally {
			rs.close();
			stmt.close();
			if(!adminMode) { //adminMode时用的是c
				conn.close();
			}
		}
		return retAl;	
	}

	@Override
	public void exeSql(String SqlStr) throws SQLException {
		Connection  conn=getConn();
	    Statement stmt =  conn.createStatement();
		try {
		    stmt.executeUpdate(SqlStr);
		}
		finally {
		    stmt.close();
			if(!adminMode) { //adminMode时用的是c
				conn.close();
			}
		}
	}

	Savepoint sp = null;
	@Override
	public void BeginTrans() throws SQLException {
		//实现事务的机制？？？
		//getConn().setAutoCommit(false);

	}

	@Override
	public void CommitTrans() throws SQLException {
		/*try {
			getConn().commit();
		}
		catch(SQLException e) {
			getConn().rollback(sp);
			getConn().commit();
		}
		finally{
			getConn().setAutoCommit(true);
		}*/
	}

	@Override
	public void OpenAdmin(LinkedHashMap<String, String> dbInfo) throws ClassNotFoundException, SQLException {
		Class.forName("com.mysql.cj.jdbc.Driver");
		String connectString="jdbc:mysql://" + dbInfo.get("dbAddr") + "/" + "?autoReconnect=true&serverTimezone=UTC"
                + "&user=" + dbInfo.get("adminName") + "&password=" + dbInfo.get("adminPassword") ;
		c = DriverManager.getConnection(connectString);
		adminMode=true;
	}

	@Override
	public void CloseAdmin() throws SQLException {
		if(c!=null) {
			c.close();
		}
		c=null;
		adminMode=false;
	}

	@Override
	public boolean DbExist(LinkedHashMap<String, String> dpPars) {
		return false;
	}

	@Override
	public String DbCreate(LinkedHashMap<String, String> dpPars) throws SQLException {
		
		exeSql("create database " + dpPars.get("dbName"));
		exeSql("CREATE USER " 
				+ dpPars.get("dbUser") + "@"
				+ dpPars.get("dbAddr")
				+ " IDENTIFIED BY '" 
				+ dpPars.get("dbPassword") + "'");
		exeSql("grant all privileges on " 
				+ dpPars.get("dbName") + ".* to "
				+ dpPars.get("dbUser")+"@" 
				+ dpPars.get("dbAddr") + "");
		
		//关闭管理用户连接
		Close();
		adminMode=false;
		
		String connectionString="jdbc:mysql://" + dpPars.get("dbAddr") + "/" + dpPars.get("dbName") 
		+ "?autoReconnect=true&serverTimezone=UTC&useUnicode=true&characterEncoding=utf-8&allowPublicKeyRetrieval=true&useSSL=false"
        + "&user=" + dpPars.get("dbUser") + "&password=" + dpPars.get("dbPassword");
		//String aa="jdbc.jdbcUrl=jdbc:mysql://localhost:3306/student?useUnicode=true&characterEncoding=utf-8&useSSL=false";
		
		//打开通用连接
		//c = DriverManager.getConnection(connectionString);
			
		Open(connectionString);
		
		return connectionString;
	}

	LinkedHashMap<String, LinkedHashMap<String, LinkedHashMap<String, String>>> TablesLhm;
	ArrayList<String> createdTableList;
	LinkedHashMap<String, LinkedHashMap<String, LinkedHashMap<String, String>>> delayFieldsLhm;
	@Override
	public void createTable(LinkedHashMap<String, LinkedHashMap<String, LinkedHashMap<String, String>>> tableLhm)
			throws SQLException {
		TablesLhm=tableLhm;
		createdTableList = new ArrayList<String>();
		delayFieldsLhm = new LinkedHashMap<String, LinkedHashMap<String, LinkedHashMap<String, String>>>();
		
		for(String tableName : tableLhm.keySet()) {
			if(!createdTableList.contains(tableName)) {
				createTable(tableName, tableLhm.get(tableName), true, true);
			}
		}
		
		//生成延迟外键（字段）ALTER TABLE child ADD COLUMN parent_id INTEGER REFERENCES parent(id);		
		String tempSql = "";
		String fieldString = "";
		for(String tableName : delayFieldsLhm.keySet()) {
			tempSql = "ALTER TABLE " + tableName + " ";
	        for (LinkedHashMap<String,String> fieldLhm : delayFieldsLhm.get(tableName).values())
	        {
	            if (fieldString != "")
	            {
	                fieldString += ", ";
	            }

	            fieldString += fieldLhm.get(FieldCode) + " ";
	            String tDataType = fieldLhm.get(FieldDataType);

	            if (tDataType==FieldDataType_text)
	            {
	                fieldString += " char varying(";
	                fieldString += fieldLhm.get(FieldDataLength) + " ";
	                fieldString += ")";
	            }
	            else if (tDataType==FieldDataType_int)
	            {
	                fieldString += " int ";
	            }
	            else if (tDataType==FieldDataType_float)
	            {
	                fieldString += " float ";
	            }
	            else if (tDataType==FieldDataType_date)
	            {
	                fieldString += " datetime ";
	            }
	            else
	            {
	                fieldString += tDataType; //??
	            }
	            
	            //对其它数据库可能已经生成字段，此处只需加引用
                fieldString += " REFERENCES "
                        + fieldLhm.get(FieldForeignKeyTable) + "("
                        + fieldLhm.get(FieldForeignKeyField) + ")";
	            
	        }
	        tempSql += fieldString;
	        exeSql(tempSql);
		}
		
		TablesLhm=null;

	}

	@Override
	public void createTable(String tableName, LinkedHashMap<String, LinkedHashMap<String, String>> FieldsLhm,
			boolean recursion, boolean delay) throws SQLException {
		LinkedHashMap<String, LinkedHashMap<String, String>> delayFields=new LinkedHashMap<String, LinkedHashMap<String, String>>();
        String tempSql = "";
        tempSql += " create table ";
        tempSql += tableName;
        tempSql += " ( ";
        String fieldString = "";            //构建字段的sql串
        String primaryString = "";            //主键串
        String foreignString = "";            //主键串

        for (LinkedHashMap<String,String> fieldLhm : FieldsLhm.values())
        {
            //是否外键
            if (fieldLhm.get(FieldIsForeignKey)=="1")
            {
            	if(delay && fieldLhm.get(FieldIsForeignKeyDelay)=="1") {
            		//延迟生成，打破循环外键引用
            		delayFields.put(fieldLhm.get(FieldCode), fieldLhm);
            		continue; //对其它数据库可能需要在此生成（不做引用），延迟生成时只加引用
            	}
            	else {
            		//先生成被引用表
        			String fTableName=fieldLhm.get(FieldForeignKeyTable);
            		if(recursion && !createdTableList.contains(fTableName) && TablesLhm.containsKey(fTableName)) {
            			createTable(fTableName, TablesLhm.get(fTableName), true, true);
            		}
            		
                    foreignString += ", ";
                    foreignString += "FOREIGN KEY ("
                        + fieldLhm.get(FieldCode) + ") REFERENCES "
                        + fieldLhm.get(FieldForeignKeyTable) + "("
                        + fieldLhm.get(FieldForeignKeyField) + ")";
            	}
            }
            
            if (fieldString != "")
            {
                fieldString += ", ";
            }

            fieldString += fieldLhm.get(FieldCode) + " ";
            String tDataType = fieldLhm.get(FieldDataType);

            if (tDataType==FieldDataType_text)
            {
                fieldString += " char varying(";
                fieldString += fieldLhm.get(FieldDataLength) + " ";
                fieldString += ")";
            }
            else if (tDataType==FieldDataType_int)
            {
                fieldString += " int ";
            }
            else if (tDataType==FieldDataType_float)
            {
                fieldString += " float ";
            }
            else if (tDataType==FieldDataType_date)
            {
                fieldString += " datetime ";
            }
            else
            {
                fieldString += tDataType; //??
            }

            //是否主键
            if (fieldLhm.get(FieldIsPrimaryKey)=="1")
            {
                fieldString += " not null ";

                if (primaryString != "")
                {
                    primaryString += ", ";
                }
                primaryString += fieldLhm.get(FieldCode);

            }
            else
            {
                fieldString += " null ";
            }
        }

        tempSql += fieldString + ",constraint PK_"
            + tableName +"_" + UUID.randomUUID().toString().replace("-", "")
            + " primary key (" + primaryString + ")" + foreignString + " )  ";
        
        exeSql(tempSql);
        
        if(delay && !delayFields.isEmpty() && delayFieldsLhm!=null) {
        	delayFieldsLhm.put(tableName, delayFields);
        }
        if(recursion && createdTableList!=null) {
            createdTableList.add(tableName);
        }
	}
}
