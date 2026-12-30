package to.etc.dbutil.reverse;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.dbutil.schema.ColumnType;
import to.etc.dbutil.schema.DbCheckConstraint;
import to.etc.dbutil.schema.DbColumn;
import to.etc.dbutil.schema.DbIndex;
import to.etc.dbutil.schema.DbRelation;
import to.etc.dbutil.schema.DbRelation.RelationUpdateAction;
import to.etc.dbutil.schema.DbSchema;
import to.etc.dbutil.schema.DbTable;
import to.etc.dbutil.schema.DbUniqueConstraint;
import to.etc.dbutil.schema.DbView;
import to.etc.dbutil.schema.Package;
import to.etc.dbutil.schema.Procedure;
import to.etc.dbutil.schema.SpecialIndex;
import to.etc.dbutil.schema.Trigger;
import to.etc.util.FileTool;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Oracle kost emmers aan geld, maar de godvergeten stomme eikels zijn te achterlijk
 * om voor dat geld een fatsoenlijke JDBC driver te bouwen. Daarom moeten de meest
 * basale godvergeten calls voor Oracle worden overgeschreven omdat de metadata die
 * uit de fucking driver komt niet klopt. Wat een rotzooi.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on Nov 14, 2007
 */
public class OracleReverser extends JDBCReverser {
	static private final Set<String> IGNORE_SCHEMAS = Set.of("SYS", "SYSTEM");

	public OracleReverser(DataSource dbc, Set<ReverserOption> optionSet) {
		super(dbc, optionSet);
	}

	@Override
	public String getIdent() {
		return "Generic ORACLE Database reverse-engineering plug-in";
	}

	@Override
	protected void afterLoad(@NonNull Connection dbc, @NonNull DbSchema schema) throws Exception {
		super.afterLoad(dbc, schema);

		//-- Append extra ORACLE data from meta (column and table comments)
		updateTableComments(dbc, schema);
	}

	@Override
	protected String translateSchemaName(@NonNull Connection dbc, @Nullable String name) throws Exception {
		if(name != null) {
			if(IGNORE_SCHEMAS.contains(name.toUpperCase())) {
				return null;
			}
			return name.toUpperCase();
		}

		//-- Get current schema
		PreparedStatement ps = null;
		ResultSet rs = null;
		try {
			ps = dbc.prepareStatement("select user from dual");
			rs = ps.executeQuery();
			if(!rs.next())
				throw new SQLException("No result");
			String schma = rs.getString(1);
			if(schma != null && IGNORE_SCHEMAS.contains(schma.toUpperCase())) {
				return null;
			}
			return schma;
		} finally {
			FileTool.closeAll(rs, ps);
		}
	}

	/**
	 * Use the name of the user as the default schema name.
	 */
	@Override
	public String getDefaultSchemaName() throws Exception {
		Connection dbc = getDataSource().getConnection();
		try(PreparedStatement ps = dbc.prepareStatement("select user from dual");
			ResultSet rs = ps.executeQuery()) {
			if(rs.next())
				return rs.getString(1);
			return "SYSTEM";
		} finally {
			if(!isKeepConnectionsOpen()) {
				FileTool.closeAll(dbc);
			}
		}
	}

	/**
	 * Override column reverser because crap oracle driver does not properly return column lengths.
	 */
	@Override
	public void reverseColumns(@NonNull Connection dbc, @NonNull Set<DbSchema> schema) throws Exception {
		columnScanner(dbc, schema, null);
	}

	@SuppressWarnings("squid:S2695") // The preparedStatement does have parameters
	private void columnScanner(@NonNull Connection dbc, @NonNull Set<DbSchema> schemaSet, @Nullable String tablename) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		List<DbColumn> columnList = new ArrayList<>();
		Map<String, DbColumn> columnMap = new HashMap<>();

		Set<DbTable> unusedTableSet = new HashSet<>();
		for(DbSchema schema : schemaSet) {
			unusedTableSet.addAll(schema.getTables());
		}

		try {
			String extrawhere = tablename == null ? "" : " and c.table_name=?";
			ps = dbc.prepareStatement(
				"select c.owner, c.table_name,c.column_name,c.data_type,c.data_precision,c.data_scale,c.nullable,c.column_id,c.char_length,c.char_used, r.comments"
					+ " from all_tab_columns c left outer join all_col_comments r"
					+ " on c.owner=r.owner and c.table_name=r.table_name and c.column_name=r.column_name"
					+ " where 1=1 " + extrawhere + " order by c.table_name, c.column_id"
			);
			if(null != tablename)
				ps.setString(1, tablename);
			rs = ps.executeQuery();
			String last = "";
			DbTable t = null;
			while(rs.next()) {
				int i = 1;
				String schn = rs.getString(i++);
				DbSchema schema = findSchema(schemaSet, schn);
				if(null == schema)
					continue;

				String tn = rs.getString(i++);
				String cn = rs.getString(i++);
				String typename = rs.getString(i++);
				int precision = rs.getInt(i++);
				if(rs.wasNull())
					precision = -1;
				int scale = rs.getInt(i++);
				if(rs.wasNull())
					scale = -1;
				String s = rs.getString(i++);
				boolean nullable = s == null || s.equalsIgnoreCase("Y");

				i++;

				int charlen = rs.getInt(i++);
				if(rs.wasNull())
					charlen = -1;
				s = rs.getString(i++);
				String remark = rs.getString(i++);

				if(!last.equals(tn)) {
					//-- New table. Lookkitup
					t = schema.findTable(tn);
					last = tn;
					if(t != null) {
						unusedTableSet.remove(t);
						columnList = new ArrayList<>();
						columnMap = new HashMap<>();
						t.initializeColumns(columnList, columnMap);
					}
				}
				if(t == null)
					continue; // Skip unknown tables (usually BIN$ crapshit from the recycle kludge)

				DbColumn c = t.findColumn(cn);
				if(c != null)
					throw new IllegalStateException("Duplicate column " + cn + " in table " + tn + "!?!?!");

				//-- Create this column thingy..
				int daty = oracleTypeToSQLType(typename);
				ColumnType ct = null;
				if(daty != Integer.MAX_VALUE) {
					ct = decodeColumnType(schema, daty, typename);
				}
				if(ct == null) {
					System.err.println("Unknown type: SQLType " + daty + " (" + typename + ") in " + t.getName() + "." + cn);
					ct = ColumnType.UNKNOWN;
				}

				switch(daty) {
					default:
						break;
					case Types.VARCHAR:
					case Types.CHAR:
						precision = charlen;
				}

				c = new DbColumn(t, cn, ct, charlen, precision, scale, nullable, Boolean.FALSE);
				if(null != columnMap.put(cn, c))
					throw new IllegalStateException("Duplicate column name '" + cn + "' in table " + t.getName());
				columnList.add(c);

				c.setPlatformTypeName(typename);
				c.setSqlType(daty);
				c.setComment(remark);
			}

			//-- Always initialize all remaining tables
			for(DbTable tbl : unusedTableSet) {
				tbl.initializeColumns(new ArrayList<>(), new HashMap<>());            // Empty column set
			}

			//msg("Loaded " + t.getName() + ": " + columnMap.size() + " columns");
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
		}
	}

	@Override
	public void reverseColumns(Connection dbc, DbTable t) throws Exception {
		DbSchema schema = t.getSchema();
		Set<DbSchema> set = new HashSet<>();
		set.add(schema);
		columnScanner(dbc, set, t.getName());
	}

	static private Map<String, Integer> m_typeMap = new HashMap<>();

	static public void registerType(String t, int c) {
		m_typeMap.put(t.toLowerCase(), Integer.valueOf(c));
	}

	static public int oracleTypeToSQLType(String s) {
		s = s.toLowerCase();
		Integer i = m_typeMap.get(s);
		if(i == null) {
			if(s.startsWith("timestamp"))
				return Types.TIMESTAMP;
			return Integer.MAX_VALUE;                // Indicate a problem
			//throw new IllegalStateException("Unknown Oracle type '" + s + "'");
		}
		return i.intValue();
	}

	//    protected void  updateColumnComments(Schema s) throws Exception {
	//        PreparedStatement ps = null;
	//        ResultSet rs = null;
	//        try
	//        {
	//            int cc = 0;
	//            ps	= dbc().prepareStatement(
	//                "select table_name,column_name,comments from user_col_comments"
	//            );
	//            rs	= ps.executeQuery();
	//            while(rs.next()) {
	//                String  tn  = rs.getString(1);
	//                String  cn  = rs.getString(2);
	//                String  cmt = rs.getString(3);
	//                if(cmt == null)
	//                    continue;
	//                Table   t   = s.findTable(tn);
	//                if(t != null) {
	//                    Column c = t.findColumn(cn);
	//                    if(c != null) {
	//                        c.setComment(cmt);
	//                        cc++;
	//                    }
	//                }
	//            }
	//            msg("Loaded "+cc+" column comments");
	//        }
	//        finally
	//        {
	//            try { if(rs != null) rs.close(); } catch(Exception x){}
	//            try { if(ps != null) ps.close(); } catch(Exception x){}
	//        }
	//    }
	protected void updateTableComments(@NonNull Connection dbc, DbSchema s) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		try {
			int cc = 0;
			ps = dbc.prepareStatement("select table_name,comments from user_tab_comments where TABLE_TYPE='TABLE'");
			rs = ps.executeQuery();
			while(rs.next()) {
				String tn = rs.getString(1);
				String cmt = rs.getString(2);
				if(cmt == null)
					continue;
				DbTable t = s.findTable(tn);
				if(t != null) {
					t.setComments(cmt);
					cc++;
				}
			}
			report(ReverserOption.ReverseTables, ProgressType.Log, "Loaded " + cc + " table comments");
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
		}
	}

	@Override
	protected boolean isValidTable(ResultSet rs) throws Exception {
		return !rs.getString("TABLE_NAME").startsWith("BIN$");
	}

	/**
	 * Temp constraint data from dictionary.
	 *
	 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
	 * Created on Nov 13, 2007
	 */
	private static class Cons {
		String m_name;

		String m_table;

		String m_owner;

		String m_remoteOwner;

		String m_remoteConstraint;

		public Cons(String name, String owner, String table, String remoteOwner, String remoteConstraint) {
			m_name = name;
			m_owner = owner;
			m_table = table;
			m_remoteOwner = remoteOwner;
			m_remoteConstraint = remoteConstraint;
		}
	}

	/**
	 * Get a list of either parent or child constraints.
	 */
	@NonNull
	private List<Cons> getRelationConstraints(@NonNull Connection dbc, @NonNull DbTable table, boolean asparent) throws Exception {
		List<Cons> list = new ArrayList<>();
		PreparedStatement ps = null;
		ResultSet rs = null;
		try {
			//-- Select list of referential constraints,
			String sql = "select a.constraint_name, a.owner, a.table_name, a.r_owner, a.r_constraint_name, a.delete_rule from all_constraints a";
			if(asparent) {
				sql += ", all_constraints b where a.r_constraint_name = b.constraint_name and a.r_owner = b.owner and a.constraint_type = 'R' and b.table_name=? and b.owner=?";
			} else {
				sql += " where a.constraint_type='R' and a.table_name=? and a.owner=? ";
			}

			ps = dbc.prepareStatement(sql);
			ps.setString(1, table.getName());
			ps.setString(2, table.getSchema().getName());
			rs = ps.executeQuery();
			while(rs.next()) {
				String name = rs.getString(1);
				if(name.startsWith("BIN$"))
					continue;
				Cons c = new Cons(name, rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5));
				//String action = rs.getString(6);
				list.add(c);
			}
			return list;
		} finally {
			FileTool.closeAll(rs, ps);
		}
	}

	/**
	 * Get the columns of one side of a relation, in constraint order. Returns null, after reporting
	 * a warning, when the schema, table or a column is not part of what was reversed, or when the
	 * table is not accessible to the current user.
	 */
	@Nullable
	private List<DbColumn> findRelationColumns(@NonNull Connection dbc, @NonNull String owner, @NonNull String constraintName) throws Exception {
		DbSchema schema = findSchema(owner);
		if(null == schema) {
			report(ReverserOption.ReverseRelations, ProgressType.Warning, "Schema " + owner + " of constraint " + constraintName + " is not reversed");
			return null;
		}

		PreparedStatement ps = null;
		ResultSet rs = null;
		List<DbColumn> res = new ArrayList<>();
		try {
			ps = dbc.prepareStatement("select column_name, table_name, position from all_cons_columns where owner=? and constraint_name=? order by position");
			ps.setString(1, owner);
			ps.setString(2, constraintName);
			rs = ps.executeQuery();
			while(rs.next()) {
				String cn = rs.getString(1);
				String tn = rs.getString(2);
				DbTable tbl = schema.findTable(tn);
				if(null == tbl) {
					report(ReverserOption.ReverseRelations, ProgressType.Warning, "Can't find table " + tn + " in schema " + owner + " for constraint " + constraintName);
					return null;
				}
				DbColumn col = tbl.findColumn(cn);
				if(null == col) {
					report(ReverserOption.ReverseRelations, ProgressType.Warning, "Can't find column " + tn + "." + cn + " in schema " + owner + " for constraint " + constraintName);
					return null;
				}

				res.add(col);
			}

			//-- ALL_CONSTRAINTS shows a foreign key to a table we have no rights on, but ALL_CONS_COLUMNS does not show that table's columns.
			if(res.isEmpty()) {
				report(ReverserOption.ReverseRelations, ProgressType.Warning, "No columns visible for constraint " + owner + "." + constraintName + " (no access to its table?)");
				return null;
			}
			return res;
		} finally {
			FileTool.closeAll(rs, ps);
		}
	}

	@Override
	public void reverseParentRelation(Connection dbc, DbTable table) throws Exception {
		reverseRelation(dbc, table, true);
	}

	@Override
	public void reverseChildRelations(Connection dbc, DbTable table) throws Exception {
		reverseRelation(dbc, table, false);
	}

	private void reverseRelation(Connection dbc, DbTable table, boolean parent) throws Exception {
		List<Cons> list = getRelationConstraints(dbc, table, parent);
		if(list.isEmpty())
			return;
		for(Cons c : list) {
			List<DbColumn> childColumns = findRelationColumns(dbc, c.m_owner, c.m_name);                        // Get all columns in the FK part
			List<DbColumn> parentColumns = findRelationColumns(dbc, c.m_remoteOwner, c.m_remoteConstraint);     // Get all columns in the PK part
			if(null == childColumns || null == parentColumns) {
				report(ReverserOption.ReverseRelations, ProgressType.Warning, "Skipping relation " + c.m_owner + "." + c.m_name);
				continue;
			}

			DbRelation rel = createRelation(c.m_owner, c.m_name, parentColumns, childColumns);
			if(!rel.getParent().internalGetParentRelationList().contains(rel)) {
				rel.getParent().internalGetParentRelationList().add(rel);
				rel.getChild().internalGetChildRelationList().add(rel);
			}
		}
	}

	@NonNull
	private DbRelation createRelation(@NonNull String owner, @NonNull String name, @NonNull List<DbColumn> parentColumns, @NonNull List<DbColumn> childColumns) {
		if(parentColumns.size() != childColumns.size())
			throw new IllegalStateException("Parent and child column lists do not have the same size for constraint=" + owner + "." + name);
		if(parentColumns.isEmpty())
			throw new IllegalStateException("No children in constraint " + owner + "." + name);
		DbTable pt = parentColumns.get(0).getTable();
		DbTable ct = childColumns.get(0).getTable();
		DbRelation rel = new DbRelation(pt, ct, RelationUpdateAction.None, RelationUpdateAction.None);        // FIXME Need to find cascade rules
		rel.setName(name);

		for(int i = 0; i < parentColumns.size(); i++) {
			rel.addPair(parentColumns.get(i), childColumns.get(i));
		}
		return rel;
	}

	/**
	 * Override because the stupid Oracle driver does not report a constraint name.
	 */
	@Override
	protected void reverseRelations(@NonNull Connection dbc, DbTable t) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		PreparedStatement ps2 = null;
		ResultSet rs2 = null;

		List<Cons> list = getRelationConstraints(dbc, t, true);
		if(list.isEmpty())
			return;
		try {

			/*
			 * Handle every relation found by locating the matching columns from each table
			 */
			ps = dbc.prepareStatement("select column_name from all_cons_columns where owner=? and constraint_name=? order by position");
			ps2 = dbc.prepareStatement("select column_name, table_name from all_cons_columns where owner=? and constraint_name=? order by position");
			for(Cons sp : list) {
				DbRelation rel = null;
				//-- Prepare FK part,
				ps.setString(1, t.getSchema().getName());
				ps.setString(2, sp.m_name);
				rs = ps.executeQuery();

				//-- Prepare PK part,
				ps2.setString(1, sp.m_remoteOwner);
				ps2.setString(2, sp.m_remoteConstraint); // Constraint name on the other side
				rs2 = ps2.executeQuery();
				DbTable pt = null;

				while(rs.next()) {
					String cn = rs.getString(1);
					DbColumn fkc = t.findColumn(cn);
					if(fkc == null) {
						report(ReverserOption.ReverseRelations, ProgressType.Error, "Unknown column " + cn + " in table " + t + " for foreign key constraint " + sp.m_name);
					} else {

						//-- We must have a matching column on the other (PK) side,
						if(!rs2.next()) {
							report(ReverserOption.ReverseRelations, ProgressType.Error, "Unmatched column " + cn + " in PK table for foreign key constraint " + sp.m_name);
						} else {
							String pkcn = rs2.getString(1);
							if(pt == null) {
								String pktn = rs2.getString(2);
								pt = t.getSchema().findTable(pktn);
								if(pt == null) {
									report(ReverserOption.ReverseRelations, ProgressType.Error, "Can't find table for PK " + pktn + " in PK table for foreign key constraint " + sp.m_name);
								} else {
									if(rel == null) {
										//-- Create the relation too.
										rel = new DbRelation(pt, t, RelationUpdateAction.None, RelationUpdateAction.None);        // FIXME Need to find cascade rule
										rel.setName(sp.m_name);
										pt.getParentRelationList().add(rel);
										t.getChildRelationList().add(rel);
									}
									DbColumn pkc = pt.findColumn(pkcn);
									if(pkc == null) {
										report(ReverserOption.ReverseRelations, ProgressType.Error, "Unknown column " + pkcn + " in PK table " + pt + " for foreign key constraint " + sp.m_name);
									} else if(null != rel) {
										rel.addPair(pkc, fkc);
									}
								}

							}
						}
					}
				}
				rs.close();
				rs2.close();
			}
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
			try {
				if(rs2 != null)
					rs2.close();
			} catch(Exception x) {
			}
			try {
				if(ps2 != null)
					ps2.close();
			} catch(Exception x) {
			}
		}
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Oracle Views reverser.								*/
	/*--------------------------------------------------------------*/

	/**
	 * This uses the Oracle datadict plus the DBMS_METADATA package
	 * to obtain the view definitions.
	 */
	@Override
	public void reverseViews(@NonNull Connection dbc, @NonNull Set<DbSchema> schemaSet) throws Exception {
		try(PreparedStatement ps = dbc.prepareStatement("select view_name,text from all_views where owner=?")) {
			int count = 0;
			for(DbSchema schema : schemaSet) {
				ps.setString(1, schema.getName().toUpperCase());
				try(ResultSet rs = ps.executeQuery()) {
					while(rs.next()) {
						String name = rs.getString(1);
						String sql = rs.getString(2);
						DbView v = new DbView(name, sql);
						schema.addView(v);
						count++;
					}
				}
			}
			System.out.println(this + ": loaded " + count + " views");
		}
	}

	@Override
	public void reverseProcedures(@NonNull Connection dbc, @NonNull DbSchema schema) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		PreparedStatement ps2 = null;
		ResultSet rs2 = null;
		try {
			ps2 = dbc.prepareStatement("select dbms_metadata.get_ddl(?,?) from dual");
			//			ps	= dbc().prepareStatement("select object_name,object_type from all_procedures where owner=? and object_type in ('PROCEDURE', 'FUNCTION')");
			ps = dbc.prepareStatement("select object_name,object_type from all_objects where owner=? and object_type in ('PROCEDURE', 'FUNCTION')");
			ps.setString(1, schema.getName().toUpperCase());
			rs = ps.executeQuery();
			while(rs.next()) {
				String name = rs.getString(1);
				String type = rs.getString(2);

				ps2.setString(1, type);
				ps2.setString(2, name);

				try {
					rs2 = ps2.executeQuery();
					if(!rs2.next())
						report(ReverserOption.ReverseProcedures, ProgressType.Warning, "No DDL for " + type + " " + name + "; skipped.");
					else {
						String ddl = rs2.getString(1);
						Procedure p = new Procedure(name, ddl);
						schema.addProcedure(p);
					}
				} catch(Exception x) {
					report(ReverserOption.ReverseProcedures, ProgressType.Warning, "Can't get DDL for " + type + " " + name + ": " + x);
				} finally {
					FileTool.closeAll(rs2);
					rs2 = null;
				}
			}
			System.out.println(this + ": loaded " + schema.getProcedureMap().size() + " procedures");
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
			try {
				if(rs2 != null)
					rs2.close();
			} catch(Exception x) {
			}
			try {
				if(ps2 != null)
					ps2.close();
			} catch(Exception x) {
			}
		}
	}

	@Override
	public void reversePackages(@NonNull Connection dbc, @NonNull DbSchema schema) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		PreparedStatement ps2 = null;
		ResultSet rs2 = null;
		try {
			ps2 = dbc.prepareStatement("select dbms_metadata.get_ddl(?,?) from dual");
			ps = dbc.prepareStatement("select object_name,object_type from all_objects where owner=? and OBJECT_TYPE='PACKAGE'");
			ps.setString(1, schema.getName().toUpperCase());
			rs = ps.executeQuery();
			while(rs.next()) {
				String name = rs.getString(1);
				String type = rs.getString(2);

				ps2.setString(1, type);
				ps2.setString(2, name);
				try {
					rs2 = ps2.executeQuery();
					if(!rs2.next())
						report(ReverserOption.ReverseProcedures, ProgressType.Warning, "No DDL for package " + name + "; skipped.");
					else {
						String def = rs2.getString(1);
						rs2.close();

						//-- Get package body
						ps2.setString(1, type);
						ps2.setString(2, name);
						rs2 = ps2.executeQuery();
						if(!rs2.next())
							report(ReverserOption.ReverseProcedures, ProgressType.Warning, "No DDL for package BODY " + name + "; skipped.");
						else {
							String body = rs2.getString(1);
							Package p = new Package(name, def, body);
							schema.addPackage(p);
						}
					}
				} catch(Exception x) {
					report(ReverserOption.ReverseProcedures, ProgressType.Warning, "Cannot get package details for " + type + " " + name + ": " + x);
				} finally {
					FileTool.closeAll(rs2);
					rs2 = null;
				}
			}
			System.out.println(this + ": loaded " + schema.getPackageMap().size() + " packages");
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
			try {
				if(rs2 != null)
					rs2.close();
			} catch(Exception x) {
			}
			try {
				if(ps2 != null)
					ps2.close();
			} catch(Exception x) {
			}
		}
	}

	@Override
	public void reverseTriggers(@NonNull Connection dbc, @NonNull DbSchema schema) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		PreparedStatement ps2 = null;
		ResultSet rs2 = null;
		try {
			ps2 = dbc.prepareStatement("select dbms_metadata.get_ddl(?,?) from dual");
			ps = dbc.prepareStatement("select object_name from all_objects where owner=? and object_type='TRIGGER' and object_name not like 'BIN$%'");
			ps.setString(1, schema.getName().toUpperCase());
			rs = ps.executeQuery();
			while(rs.next()) {
				String name = rs.getString(1);

				ps2.setString(1, "TRIGGER");
				ps2.setString(2, name);
				try {
					rs2 = ps2.executeQuery();
					if(!rs2.next())
						report(ReverserOption.ReverseProcedures, ProgressType.Warning, "No DDL for TRIGGER " + name + "; skipped.");
					else {
						String ddl = rs2.getString(1);
						Trigger t = new Trigger(name, ddl);
						schema.addTrigger(t);
					}
				} catch(Exception x) {
					report(ReverserOption.ReverseProcedures, ProgressType.Warning, "Failed to get details for trigger " + schema.getName() + "." + name + ": " + x);
				} finally {
					FileTool.closeAll(rs2);
					rs2 = null;
				}
			}
			report(ReverserOption.ReverseProcedures, ProgressType.Log, this + ": loaded " + schema.getTriggerMap().size() + " triggers");
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
			try {
				if(rs2 != null)
					rs2.close();
			} catch(Exception x) {
			}
			try {
				if(ps2 != null)
					ps2.close();
			} catch(Exception x) {
			}
		}
	}

	@Override
	public void reverseConstraints(@NonNull Connection dbc, @NonNull Set<DbSchema> schemaSet) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		try {
			ps = dbc.prepareStatement(
				"select owner,constraint_name,constraint_type,table_name,search_condition,generated,index_name" + " from all_constraints where constraint_type in ('U', 'C')");
			rs = ps.executeQuery();
			while(rs.next()) {
				int i = 1;

				String owner = rs.getString(i++);
				DbSchema schema = findSchema(schemaSet, owner);
				if(null == schema)
					continue;

				String cn = rs.getString(i++);
				String type = rs.getString(i++);
				String tn = rs.getString(i++);
				String srch = rs.getString(i++);
				String s = rs.getString(i++);
				String ixnm = rs.getString(i++);
				boolean generated = s != null && s.equalsIgnoreCase("GENERATED NAME");
				if(cn.startsWith("BIN$") || tn.startsWith("BIN$"))
					continue;

				DbTable ct = schema.findTable(tn);
				if(ct == null) {
					report(ReverserOption.ReverseConstraints, ProgressType.Warning, "Cannot find table " + tn + " mentioned in constraint " + cn);
					continue;
				}

				if(type.equalsIgnoreCase("C")) {
					//-- Handle duplicate not-null stuff. These all have a generated name and end in "is not null"
					if(generated && srch.toLowerCase().endsWith(" is not null"))
						continue;

					//-- Add a check constraint to the table.
					DbCheckConstraint cc = new DbCheckConstraint(cn, srch);
					ct.addConstraint(cc);
				} else if(type.equalsIgnoreCase("U")) {
					//-- Unique constraint, enforced by an index usually.
					if(ixnm == null) {
						report(ReverserOption.ReverseConstraints, ProgressType.Warning, "Index for unique constraint is not specified.");
						continue;
					}
					DbIndex bix = ct.findIndex(ixnm);
					if(bix == null) {
						report(ReverserOption.ReverseConstraints, ProgressType.Warning, "Unknown backing index " + ixnm + " for unique constraint " + cn);
						continue;
					}

					//-- Add unique constraint.
					DbUniqueConstraint uc = new DbUniqueConstraint(cn, bix);
					ct.addConstraint(uc);
				} else {
					report(ReverserOption.ReverseConstraints, ProgressType.Warning, "Unknown constraint type " + type);
				}
			}
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
		}
	}

	/**
	 * And of course getIndexInfo() in Oracle does not work either. Fine
	 * piece of work.
	 */
	@Override
	public void reverseIndexes(@NonNull Connection dbc, @NonNull Set<DbSchema> schemaSet) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		PreparedStatement ps3 = null;
		ResultSet rs3 = null;
		PreparedStatement ps2 = null;
		ResultSet rs2 = null;
		Map<DbTable, Map<String, DbIndex>> indexMapMap = new HashMap<>();

		try {
			ps2 = dbc.prepareStatement("select dbms_metadata.get_ddl('INDEX', ?) from dual");
			ps3 = dbc.prepareStatement("select column_name, descend from all_ind_columns where index_owner=? and index_name=? order by column_position");

			ps = dbc.prepareStatement("select owner,index_name,index_type,table_name,uniqueness,tablespace_name from all_indexes");
			rs = ps.executeQuery();
			while(rs.next()) {
				int i = 1;

				String owner = rs.getString(i++);
				DbSchema schema = findSchema(schemaSet, owner);
				if(null == schema)
					continue;

				String name = rs.getString(i++);
				String type = rs.getString(i++);
				String tn = rs.getString(i++);
				String s = rs.getString(i++);
				boolean unique = s != null && s.equalsIgnoreCase("UNIQUE");
				String tsn = rs.getString(i++);
				DbTable it = schema.findTable(tn);

				if("NORMAL".equalsIgnoreCase(type)) {
					//-- Normal column-based index,
					if(it == null) {
						report(ReverserOption.ReverseIndexes, ProgressType.Warning, "Index " + name + " on unknown table " + tn + " skipped");
						continue;
					}
					DbIndex ix = new DbIndex(it, name, unique);

					Map<String, DbIndex> imap = indexMapMap.get(it);
					if(null == imap) {
						imap = new HashMap<>();
						indexMapMap.put(it, imap);
						it.setIndexMap(imap);
					}
					imap.put(name, ix);
					schema.addIndex(ix);
					ix.setTablespace(tsn);

					ps3.setString(1, schema.getName().toUpperCase());
					ps3.setString(2, name);
					rs3 = ps3.executeQuery();
					while(rs3.next()) {
						String cn = rs3.getString(1);
						s = rs3.getString(2);
						boolean desc = s != null && s.equalsIgnoreCase("DESC");
						DbColumn c = it.findColumn(cn);
						if(c == null) {
							report(ReverserOption.ReverseIndexes, ProgressType.Warning, "Unknown column " + tn + "." + cn + " in index " + name);
							//throw new IllegalStateException("Unknown column " + tn + "." + cn + " in index " + name);
						} else {
							ix.addColumn(c, desc);
						}
					}
					rs3.close();
				} else { // if("FUNC".equalsIgnoreCase(type)) {
					//-- All others: get DDL
					ps2.setString(1, name);

					rs2 = null;
					try {
						rs2 = ps2.executeQuery();
						if(!rs2.next()) {
							report(ReverserOption.ReverseIndexes, ProgressType.Warning, "Cannot obtain index DDL for index=" + name);
							continue;
						}
						String ddl = rs2.getString(1);
						SpecialIndex sx = new SpecialIndex(name, ddl);
						schema.addSpecialIndex(sx);
						rs2.close();
					} catch(Exception x) {
						report(ReverserOption.ReverseIndexes, ProgressType.Warning, "Cannot obtain index DDL for index=" + name + ": " + x);
					} finally {
						FileTool.closeAll(rs2);
						rs2 = null;
					}

				} //else throw new IllegalStateException("Unexpected index type "+type);
			}
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
			try {
				if(rs2 != null)
					rs2.close();
			} catch(Exception x) {
			}
			try {
				if(ps2 != null)
					ps2.close();
			} catch(Exception x) {
			}
			try {
				if(rs3 != null)
					rs3.close();
			} catch(Exception x) {
			}
			try {
				if(ps3 != null)
					ps3.close();
			} catch(Exception x) {
			}
		}
	}

	/**
	 * Must be overridden to properly handle lazy index initialization.
	 *
	 * @see to.etc.dbutil.reverse.JDBCReverser#reverseIndexes(java.sql.Connection, to.etc.dbutil.schema.DbTable)
	 */
	@Override
	public void reverseIndexes(Connection dbc, DbTable t) throws Exception {
		PreparedStatement ps = null;
		ResultSet rs = null;
		PreparedStatement ps3 = null;
		ResultSet rs3 = null;
		PreparedStatement ps2 = null;
		ResultSet rs2 = null;
		Map<String, DbIndex> indexMap = new HashMap<>();

		try {
			ps2 = dbc.prepareStatement("select dbms_metadata.get_ddl('INDEX', ?) from dual");
			ps3 = dbc.prepareStatement("select column_name, descend from all_ind_columns where index_owner=? and index_name=? order by column_position");
			ps = dbc.prepareStatement("select index_name,index_type,table_name,uniqueness,tablespace_name from all_indexes where owner=? and table_name=?");
			ps.setString(1, t.getSchema().getName().toUpperCase());
			ps.setString(2, t.getName().toUpperCase());
			rs = ps.executeQuery();
			while(rs.next()) {
				String name = rs.getString(1);
				String type = rs.getString(2);
				String tn = rs.getString(3);
				String s = rs.getString(4);
				boolean unique = s != null && s.equalsIgnoreCase("UNIQUE");
				String tsn = rs.getString(5);

				if("NORMAL".equalsIgnoreCase(type)) {
					//-- Normal column-based index,
					DbIndex ix = new DbIndex(t, name, unique);
					indexMap.put(name, ix);
					ix.setTablespace(tsn);

					ps3.setString(1, t.getSchema().getName().toUpperCase());
					ps3.setString(2, name);
					rs3 = ps3.executeQuery();
					while(rs3.next()) {
						String cn = rs3.getString(1);
						s = rs3.getString(2);
						boolean desc = s != null && s.equalsIgnoreCase("DESC");
						DbColumn c = t.findColumn(cn);
						if(c == null) {
							report(ReverserOption.ReverseIndexes, ProgressType.Warning, "Unknown column " + tn + "." + cn + " in index " + name + ", removing index");
							indexMap.remove(name);
							continue;
						}
						ix.addColumn(c, desc);
					}
					rs3.close();
				} else { // if("FUNC".equalsIgnoreCase(type)) {
					try {
						//-- All others: get DDL
						ps2.setString(1, name);
						rs2 = ps2.executeQuery();
						if(!rs2.next()) {
							report(ReverserOption.ReverseIndexes, ProgressType.Warning, "Cannot obtain index DDL for index=" + name);
							continue;
						}
						//String ddl = rs2.getString(1);
						rs2.close();
					} catch(Exception x) {
						report(ReverserOption.ReverseIndexes, ProgressType.Warning, "Cannot obtain index DDL for index=" + name);
					}

				} //else throw new IllegalStateException("Unexpected index type "+type);
			}
			t.setIndexMap(indexMap);
		} finally {
			try {
				if(rs != null)
					rs.close();
			} catch(Exception x) {
			}
			try {
				if(ps != null)
					ps.close();
			} catch(Exception x) {
			}
			try {
				if(rs2 != null)
					rs2.close();
			} catch(Exception x) {
			}
			try {
				if(ps2 != null)
					ps2.close();
			} catch(Exception x) {
			}
			try {
				if(rs3 != null)
					rs3.close();
			} catch(Exception x) {
			}
			try {
				if(ps3 != null)
					ps3.close();
			} catch(Exception x) {
			}
		}
	}

	static {
		registerType("varchar", Types.VARCHAR);
		registerType("varchar2", Types.VARCHAR);
		registerType("binary_double", Types.DOUBLE);
		registerType("BLOB", Types.BLOB);
		registerType("CHAR", Types.CHAR);
		registerType("CLOB", Types.CLOB);
		registerType("DATE", Types.TIMESTAMP);
		registerType("FLOAT", Types.FLOAT);
		registerType("LONG", Types.LONGVARBINARY);
		registerType("LONG RAW", Types.LONGVARBINARY);
		registerType("NCHAR", Types.CHAR);
		registerType("NCLOB", Types.CLOB);
		registerType("NUMBER", Types.NUMERIC);
		registerType("NVARCHAR2", Types.VARCHAR);
		registerType("RAW", Types.VARBINARY);
		registerType("ROWID", Types.VARCHAR);
	}

	@Override
	public boolean isOracleLimitSyntaxDisaster() {
		return true;
	}
}
