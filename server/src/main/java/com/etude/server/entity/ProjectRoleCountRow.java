package com.etude.server.entity;

/** 项目内可写人数与只读人数。 */
public class ProjectRoleCountRow {

  private Integer editable;
  private Integer readonly;

  public Integer getEditable() {
    return editable;
  }

  public void setEditable(Integer editable) {
    this.editable = editable;
  }

  public Integer getReadonly() {
    return readonly;
  }

  public void setReadonly(Integer readonly) {
    this.readonly = readonly;
  }
}
